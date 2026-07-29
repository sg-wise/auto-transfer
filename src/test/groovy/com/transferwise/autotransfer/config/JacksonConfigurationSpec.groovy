package com.transferwise.autotransfer.config

import com.fasterxml.jackson.databind.ObjectMapper
import com.transferwise.tasks.domain.TaskVersionId
import spock.lang.Specification

class JacksonConfigurationSpec extends Specification {

  static def jackson2Mapper() {
    new JacksonConfiguration().jackson2ObjectMapper()
  }

  def "TaskVersionId serializes to 'uuid-version' string with taskVersionIdJackson2Module"() {
    given:
      def id = UUID.fromString("550e8400-e29b-41d4-a716-446655440000")
      def taskVersionId = new TaskVersionId(id, 3)

    when:
      def json = jackson2Mapper().writeValueAsString(taskVersionId)

    then: "serialized as a plain string in 'uuid-version' format, not a nested object"
      json == '"550e8400-e29b-41d4-a716-446655440000-3"'
  }

  def "TaskVersionId without module serializes as a plain object"() {
    given:
      def id = UUID.fromString("550e8400-e29b-41d4-a716-446655440000")
      def taskVersionId = new TaskVersionId(id, 3)
      def mapperWithoutModule = new ObjectMapper()

    when:
      def json = mapperWithoutModule.writeValueAsString(taskVersionId)

    then: "without the module, Jackson 2 ignores the Jackson 3 annotations and serializes as a bean"
      json.contains('"id"')
      json.contains('"version"')
      !json.startsWith('"')
  }

  def "TaskVersionId round-trips correctly with taskVersionIdJackson2Module"() {
    given:
      def id = UUID.fromString("550e8400-e29b-41d4-a716-446655440000")
      def original = new TaskVersionId(id, 7)
      def json = jackson2Mapper().writeValueAsString(original)

    when:
      def deserialized = jackson2Mapper().readValue(json, TaskVersionId)

    then:
      noExceptionThrown()
      deserialized.id == id
      deserialized.version == 7
  }
}
