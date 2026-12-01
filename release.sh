#!/bin/bash

APP_NAME="obs-scene-timer"
progname=$(basename $0)

function usage {
  cat << HEREDOC

     Usage: $progname [command]

     commands:
       patch                Release a patch version (0.0.X)
       minor                Release a minor version (0.X.0)
       major                Release a major version (X.0.0)
       -h, --help           Show this help message and exit

HEREDOC
}

function getCurrentVersion {
  grep '^version = ' build.gradle.kts | head -1 | sed -E 's/version = "([^"]+)"/\1/'
}

function setVersion {
  local new_version="$1"
  sed -i.bak -E "s/^version = \"[^\"]+\"/version = \"${new_version}\"/" build.gradle.kts && rm -f build.gradle.kts.bak
}

function releasePatch {
  ./gradlew test || exit 1
  git checkout master || exit 1

  # Create patch version
  CURRENT_VERSION=$(getCurrentVersion)
  BASE_VERSION=${CURRENT_VERSION%%-*}
  RELEASE_VERSION=$(echo "${BASE_VERSION}" | awk -F'.' '{print $1"."$2"."$3+1}')

  git merge develop || exit 1

  setVersion "${RELEASE_VERSION}" || exit 1

  pushAndRelease
}

function releaseMinor {
  ./gradlew test || exit 1
  git checkout master || exit 1
  git merge develop || exit 1

  CURRENT_VERSION=$(getCurrentVersion)
  RELEASE_VERSION=${CURRENT_VERSION%-SNAPSHOT}
  setVersion "${RELEASE_VERSION}" || exit 1

  pushAndRelease
}

function releaseMajor {
  ./gradlew test || exit 1
  git checkout master || exit 1
  git merge develop || exit 1

  CURRENT_VERSION=$(getCurrentVersion)
  BASE_VERSION=${CURRENT_VERSION%%-*}
  RELEASE_VERSION=$(echo "${BASE_VERSION}" | awk -F'.' '{print $1+1".0.0"}')
  setVersion "${RELEASE_VERSION}" || exit 1

  pushAndRelease
}

function pushAndRelease {
  RELEASE_VERSION=$(getCurrentVersion)
  echo "Release version: ${RELEASE_VERSION}"

  ./gradlew clean check packageDistributionForCurrentOS || exit 1

  git add build.gradle.kts || exit 1
  git commit -m "version release: ${RELEASE_VERSION}" || exit 1
  git tag "v${RELEASE_VERSION}" || exit 1
  git push -u origin master --tags || exit 1
}

function setNextDevelopmentVersion {
  git checkout develop || exit 1
  git rebase master || exit 1

  # Generate next (minor) development version
  RELEASE_VERSION=$(getCurrentVersion)
  BASE_VERSION=${RELEASE_VERSION%%-*}
  DEV_VERSION=$(echo "${BASE_VERSION}" | awk -F'.' '{print $1"."$2+1".0-SNAPSHOT"}')

  echo "Next development version: ${DEV_VERSION}"
  setVersion "${DEV_VERSION}" || exit 1

  git add build.gradle.kts || exit 1
  git commit -m "next development version" || exit 1
  git push -u origin develop --tags || exit 1
}

command="$1"
case $command in
  patch)
    releasePatch
    setNextDevelopmentVersion
    ;;
  minor)
    releaseMinor
    setNextDevelopmentVersion
    ;;
  major)
    releaseMajor
    setNextDevelopmentVersion
    ;;
  -h|--help)
    usage
    ;;
  *)
    echo "Invalid command"
    exit 1
    ;;
esac
