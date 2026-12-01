#!/bin/bash
set -euo pipefail

progname=$(basename "$0")

INITIAL_BRANCH=""
START_COMMIT=""
CREATED_TAG=""
MASTER_PUSHED=false
RELEASED=false
PHASE="INITIALIZING"
ROLLING_BACK=false

function usage {
  cat << HEREDOC

     Usage: $progname [command]

     commands:
       patch                      Release a patch version (0.0.X)
       minor                      Release a minor version (0.X.0)
       major                      Release a major version (X.0.0)
       build                      Build the executable for the current OS
       setversion <version>       Change version to <version>
       setNextDevelopmentVersion  Bump develop to next development version
       -h, --help                 Show this help message and exit

HEREDOC
}

function rollback {
  local exit_code=$?
  if [ "$RELEASED" = true ] || [ $exit_code -eq 0 ] || [ -z "$INITIAL_BRANCH" ]; then
    return
  fi

  if [ "$ROLLING_BACK" = true ]; then
    return
  fi
  ROLLING_BACK=true

  trap - ERR INT TERM EXIT
  set +e

  echo "" >&2
  echo "==========================================" >&2
  echo " An error occurred during release! (code: $exit_code, phase: ${PHASE})" >&2

  if [ "$MASTER_PUSHED" = true ]; then
    echo " NOTE: Master and tag were already pushed successfully." >&2
    echo " The error occurred while setting the next development version on develop." >&2
    echo " You can complete this by running: ./release.sh setNextDevelopmentVersion" >&2
    echo "==========================================" >&2
    return
  fi

  echo " Rolling back local changes to restore state..." >&2
  echo "==========================================" >&2

  # 1. Abort any active merge or rebase
  if [ -f ".git/MERGE_HEAD" ]; then
    echo "-> Aborting active git merge..." >&2
    git merge --abort >/dev/null 2>&1 || true
  fi
  if [ -d ".git/rebase-apply" ] || [ -d ".git/rebase-merge" ]; then
    echo "-> Aborting active git rebase..." >&2
    git rebase --abort >/dev/null 2>&1 || true
  fi

  # 2. Delete local tag if created but not pushed
  if [ -n "$CREATED_TAG" ]; then
    if git rev-parse "$CREATED_TAG" >/dev/null 2>&1; then
      git tag -d "$CREATED_TAG" >/dev/null 2>&1 || true
      echo "-> Removed local unpushed tag $CREATED_TAG" >&2
    fi
  fi

  # 3. Discard any changes in build.gradle.kts or working tree
  rm -f build.gradle.kts.bak >/dev/null 2>&1 || true
  git checkout -- build.gradle.kts >/dev/null 2>&1 || true
  git checkout -- . >/dev/null 2>&1 || true

  # 4. If on master, reset master back to origin/master
  local current_branch
  current_branch=$(git rev-parse --abbrev-ref HEAD 2>/dev/null || echo "")
  if [ "$current_branch" = "master" ]; then
    echo "-> Resetting master to origin/master" >&2
    git reset --hard origin/master >/dev/null 2>&1 || true
  fi

  # 5. Return to initial branch
  if [ -n "$INITIAL_BRANCH" ]; then
    echo "-> Returning to branch $INITIAL_BRANCH" >&2
    git checkout "$INITIAL_BRANCH" >/dev/null 2>&1 || true
    if [ -n "$START_COMMIT" ]; then
      git reset --hard "$START_COMMIT" >/dev/null 2>&1 || true
    fi
  fi

  echo "Rollback completed. Working directory has been restored to clean state on $INITIAL_BRANCH." >&2
}

trap rollback EXIT

function checkRequiredTools {
  local require_jpackage="${1:-true}"
  local tools=("git" "java" "sed" "awk" "cut" "grep")
  for tool in "${tools[@]}"; do
    if ! command -v "$tool" > /dev/null 2>&1; then
      echo "Error: Required tool '$tool' is not installed or not in PATH." >&2
      exit 1
    fi
  done

  if [ ! -x "./gradlew" ]; then
    echo "Error: Gradle wrapper './gradlew' not found or not executable." >&2
    exit 1
  fi

  if [ "$require_jpackage" = true ] && ! command -v "jpackage" > /dev/null 2>&1; then
    if [ -z "${JAVA_HOME:-}" ] || [ ! -x "${JAVA_HOME}/bin/jpackage" ]; then
      echo "Error: Required tool 'jpackage' (needed for packageReleaseDistributionForCurrentOS) is not installed or not in PATH / JAVA_HOME." >&2
      exit 1
    fi
  fi
}

function checkJavaVersion {
  local java_version_output
  java_version_output=$(java -version 2>&1 | head -n 1)
  local major_java_version
  major_java_version=$(echo "$java_version_output" | sed -E 's/.*version "([^"]+)".*/\1/' | cut -d'.' -f1)
  if [ "$major_java_version" = "1" ]; then
    major_java_version=$(echo "$java_version_output" | sed -E 's/.*version "([^"]+)".*/\1/' | cut -d'.' -f2)
  fi

  if [ -z "$major_java_version" ] || [ "$major_java_version" -lt 21 ]; then
    echo "Error: Java version 21 or higher is required to build and release this project." >&2
    echo "Current Java version: $java_version_output" >&2
    exit 1
  fi

  local gradle_java_version
  gradle_java_version=$(./gradlew --version 2>&1 | grep "Launcher JVM:" | sed -E 's/.*Launcher JVM:[[:space:]]*([0-9]+).*/\1/' || true)
  if [ -n "$gradle_java_version" ] && [ "$gradle_java_version" -lt 21 ]; then
    echo "Error: Gradle is configured to use Java version $gradle_java_version, but Java 21+ is required." >&2
    echo "Check JAVA_HOME or your Gradle JVM settings." >&2
    exit 1
  fi
}

function checkGitClean {
  if ! git diff-index --quiet HEAD --; then
    echo "Error: You have uncommitted changes in tracked files. Please commit or stash them before releasing." >&2
    exit 1
  fi
  if [ -n "$(git status --porcelain)" ]; then
    echo "Error: Working directory has untracked or uncommitted changes. Please clean or commit them before releasing." >&2
    exit 1
  fi
}

function checkCurrentBranch {
  local current_branch
  current_branch=$(git rev-parse --abbrev-ref HEAD)
  if [ "$current_branch" != "develop" ]; then
    echo "Error: Releases must be started from the 'develop' branch (currently on '$current_branch')." >&2
    exit 1
  fi
}

function checkBranchesExist {
  if ! git rev-parse --verify master >/dev/null 2>&1; then
    echo "Error: 'master' branch does not exist locally." >&2
    exit 1
  fi
  if ! git rev-parse --verify develop >/dev/null 2>&1; then
    echo "Error: 'develop' branch does not exist locally." >&2
    exit 1
  fi
}

function checkTagAvailable {
  local tag="v$1"
  if git rev-parse "$tag" >/dev/null 2>&1; then
    echo "Error: Git tag '$tag' already exists locally." >&2
    exit 1
  fi
  if [ -n "$(git ls-remote --tags origin "refs/tags/$tag")" ]; then
    echo "Error: Git tag '$tag' already exists on remote origin." >&2
    exit 1
  fi
}

function retry {
  local max_attempts=10
  local attempt=1
  until "$@"; do
    if [ $attempt -ge $max_attempts ]; then
      echo "Retry failed after $max_attempts attempts for command: $*" >&2
      return 1
    fi
    echo "Command failed ($*). Retrying attempt $((attempt + 1))/$max_attempts in 3s..." >&2
    sleep 3
    attempt=$((attempt + 1))
  done
}

function getCurrentVersion {
  local target="${1:-build.gradle.kts}"
  local ver=""
  if [ -f "$target" ]; then
    ver=$(grep '^version = ' "$target" | head -n 1 | sed -E 's/version = "([^"]+)"/\1/' || true)
  elif [[ "$target" == *pom.xml ]]; then
    ver=$(git show "$target" 2>/dev/null | awk -F'[><]' 'BEGIN{in_parent=0} /<parent>/{in_parent=1} /<\/parent>/{in_parent=0} /<version>/{if(!in_parent){print $3; exit}}' || true)
  else
    ver=$(git show "$target" 2>/dev/null | grep '^version = ' | head -n 1 | sed -E 's/version = "([^"]+)"/\1/' || true)
  fi
  if [ -z "$ver" ]; then
    echo "Error: Could not extract version from $target" >&2
    exit 1
  fi
  echo "$ver"
}

function calculateReleaseVersion {
  local type="$1"
  local base_source="build.gradle.kts"

  # Base release versions on the latest release on master
  if git rev-parse --verify origin/master:build.gradle.kts >/dev/null 2>&1; then
    base_source="origin/master:build.gradle.kts"
  elif git rev-parse --verify master:build.gradle.kts >/dev/null 2>&1; then
    base_source="master:build.gradle.kts"
  elif git rev-parse --verify origin/master:pom.xml >/dev/null 2>&1; then
    base_source="origin/master:pom.xml"
  elif git rev-parse --verify master:pom.xml >/dev/null 2>&1; then
    base_source="master:pom.xml"
  fi

  local current
  current=$(getCurrentVersion "$base_source")
  local clean
  clean=$(echo "$current" | sed -E 's/^v//; s/-.*$//')

  local major minor patch
  major=$(echo "$clean" | cut -d'.' -f1)
  minor=$(echo "$clean" | cut -d'.' -f2)
  patch=$(echo "$clean" | cut -d'.' -f3)

  major=${major:-0}
  minor=${minor:-0}
  patch=${patch:-0}

  case "$type" in
    patch)
      echo "${major}.${minor}.$((patch + 1))"
      ;;
    minor)
      echo "${major}.$((minor + 1)).0"
      ;;
    major)
      echo "$((major + 1)).0.0"
      ;;
    *)
      echo "Unknown release type: $type" >&2
      exit 1
      ;;
  esac
}

function calculateNextDevVersion {
  local released="$1"
  local clean
  clean=$(echo "$released" | sed -E 's/^v//; s/-.*$//')
  local major minor
  major=$(echo "$clean" | cut -d'.' -f1)
  minor=$(echo "$clean" | cut -d'.' -f2)
  echo "${major}.$((minor + 1)).0-SNAPSHOT"
}

function setVersion {
  local new_version="$1"
  sed -i.bak -E "s/^version = \"[^\"]+\"/version = \"${new_version}\"/" build.gradle.kts && rm -f build.gradle.kts.bak
  local updated_version
  updated_version=$(getCurrentVersion "build.gradle.kts")
  if [ "$updated_version" != "$new_version" ]; then
    echo "Error: Failed to update version in build.gradle.kts to '${new_version}' (got '${updated_version}')." >&2
    exit 1
  fi
}

function runRelease {
  local release_type="$1"

  local build_locally=false
  local build_local_reply
  read -r -p "Build native package locally as well? [y/N] " build_local_reply
  if [[ "$build_local_reply" =~ ^[Yy]$ ]]; then
    build_locally=true
  fi

  PHASE="PREFLIGHT_CHECKS"
  echo "==> Running pre-flight checks..."
  checkRequiredTools "$build_locally"
  checkJavaVersion
  checkGitClean
  checkCurrentBranch
  checkBranchesExist

  INITIAL_BRANCH=$(git rev-parse --abbrev-ref HEAD)
  START_COMMIT=$(git rev-parse HEAD)

  # 1. Update develop and master branches
  PHASE="UPDATE_DEVELOP"
  echo "==> Updating develop and master branches..."
  retry git pull origin develop
  retry git fetch origin master:master 2>/dev/null || retry git fetch origin master

  # 2. Run tests on develop before touching anything
  PHASE="TEST_DEVELOP"
  echo "==> Running tests on develop branch..."
  ./gradlew test

  # 3. Calculate target release version and verify tag doesn't exist
  PHASE="CALCULATE_VERSION"
  local release_version
  release_version=$(calculateReleaseVersion "$release_type")
  echo "==> Target release version: ${release_version}"
  checkTagAvailable "${release_version}"

  # 4. Checkout master and update
  PHASE="CHECKOUT_MASTER"
  echo "==> Switching to master and updating..."
  git checkout master
  retry git pull origin master

  # 5. Merge develop into master
  PHASE="MERGE_DEVELOP"
  echo "==> Merging develop into master..."
  git merge develop

  # 6. Update version in build.gradle.kts
  PHASE="UPDATE_GRADLE_VERSION"
  echo "==> Updating build.gradle.kts to ${release_version}..."
  setVersion "${release_version}"

  # 7. Verify checks and optional native package build
  PHASE="BUILD_AND_PACKAGE"
  if [ "$build_locally" = true ]; then
    echo "==> Running checks and packaging ${release_version}..."
    ./gradlew clean check packageReleaseDistributionForCurrentOS
  else
    echo "==> Running checks for ${release_version} (skipping local packaging)..."
    ./gradlew clean check
  fi

  # 8. Create release commit and tag
  PHASE="COMMIT_AND_TAG"
  echo "==> Creating release commit and git tag v${release_version}..."
  git add build.gradle.kts
  git commit -m "version release: ${release_version}"
  CREATED_TAG="v${release_version}"
  git tag "${CREATED_TAG}"

  # 9. Push master branch and tags to origin
  PHASE="PUSH_MASTER"
  echo "==> Pushing master branch and tag to origin..."
  retry git push -u origin master --tags
  MASTER_PUSHED=true

  # 10. Switch back to develop and bump to next SNAPSHOT version
  PHASE="BUMP_DEVELOP_VERSION"
  echo "==> Updating develop with next development version..."
  git checkout develop
  retry git pull origin develop
  git merge master

  local dev_version
  dev_version=$(calculateNextDevVersion "${release_version}")
  echo "==> Setting next development version: ${dev_version}"
  setVersion "${dev_version}"
  git add build.gradle.kts
  git commit -m "next development version"
  retry git push -u origin develop --tags

  RELEASED=true
  PHASE="COMPLETED"
  echo ""
  echo "=========================================="
  echo " Release v${release_version} completed successfully!"
  echo " Next development version: ${dev_version}"
  echo "=========================================="
}

function buildExecutable {
  PHASE="PREFLIGHT_CHECKS"
  echo "==> Running pre-flight checks..."
  checkRequiredTools
  checkJavaVersion

  local current_version
  current_version=$(getCurrentVersion)

  PHASE="BUILD_EXECUTABLE"
  echo "==> Building executable for version ${current_version}..."
  ./gradlew packageReleaseDistributionForCurrentOS

  PHASE="COMPLETED"
  echo ""
  echo "=========================================="
  echo " Executable build (${current_version}) completed successfully!"
  echo " Output directory: build/compose/binaries/main-release/"
  echo "=========================================="
}

command="${1:-}"
case "$command" in
  patch|minor|major)
    runRelease "$command"
    ;;
  build)
    buildExecutable
    ;;
  setNextDevelopmentVersion)
    PHASE="PREFLIGHT_CHECKS"
    checkRequiredTools
    checkJavaVersion
    checkGitClean
    checkCurrentBranch
    INITIAL_BRANCH=$(git rev-parse --abbrev-ref HEAD)
    START_COMMIT=$(git rev-parse HEAD)
    current_ver=$(getCurrentVersion)
    dev_ver=$(calculateNextDevVersion "$current_ver")
    echo "==> Setting next development version: ${dev_ver}"
    setVersion "${dev_ver}"
    git add build.gradle.kts
    git commit -m "next development version"
    retry git push -u origin develop --tags
    RELEASED=true
    ;;
  setversion)
    if [ -z "${2:-}" ]; then
      echo "Error: Version argument required for setversion command." >&2
      usage
      exit 1
    fi
    PHASE="PREFLIGHT_CHECKS"
    checkRequiredTools
    checkJavaVersion
    checkGitClean
    INITIAL_BRANCH=$(git rev-parse --abbrev-ref HEAD)
    START_COMMIT=$(git rev-parse HEAD)
    echo "==> Setting version: $2"
    setVersion "$2"
    RELEASED=true
    ;;
  -h|--help)
    usage
    ;;
  *)
    echo "Invalid command: '$command'" >&2
    usage
    exit 1
    ;;
esac
