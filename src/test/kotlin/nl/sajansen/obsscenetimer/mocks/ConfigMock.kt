package nl.sajansen.obsscenetimer.mocks

import nl.sajansen.obsscenetimer.config.ConfigDimension
import nl.sajansen.obsscenetimer.config.ConfigPoint

object ConfigMock {
    var stringProperty1: String = "stringValue1"
    var stringProperty2: String = "stringValue2"
    var longProperty1: Long = 100
    var hashMapProperty1: HashMap<String, Int> = HashMap()
    var nullableStringProperty1: String? = null
    var pointProperty1: ConfigPoint = ConfigPoint(0, 0)
    var dimensionProperty1: ConfigDimension = ConfigDimension(10, 10)
}