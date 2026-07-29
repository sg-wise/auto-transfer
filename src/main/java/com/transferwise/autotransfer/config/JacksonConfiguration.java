package com.transferwise.autotransfer.config;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.Module;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.std.StdSerializer;
import com.transferwise.tasks.domain.TaskVersionId;
import java.io.IOException;
import java.util.UUID;
import org.apache.commons.lang3.StringUtils;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

@Configuration
public class JacksonConfiguration {

  /**
   * Required during SB4.0 grace period: downstream client libraries register
   * named Jackson 2 ObjectMapper beans. Remove once those libraries no longer
   * expose Jackson 2 beans (SB4.1+).
   */
  @Bean
  @Primary
  public ObjectMapper jackson2ObjectMapper() {
    return new ObjectMapper()
      .findAndRegisterModules()
      .registerModule(taskVersionIdJackson2Module())
      .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
      .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
  }

  /**
   * Register Jackson 2 serializer/deserializer for {@link TaskVersionId}.
   * <p>
   * {@code TaskVersionId} from tw-tasks-management-sb4 uses Jackson 3 ({@code tools.jackson}) annotations, which are not
   * recognised by the Jackson 2 {@code ObjectMapper} used for HTTP responses
   * ({@code spring.http.converters.preferred-json-mapper=jackson2}). Without this module, Jackson 2 would serialise
   * {@code TaskVersionId} as a plain object {@code {"id": "...", "version": 5}} instead of the expected
   * {@code "uuid-version"} string, breaking the backoffice UI.
   */
  @Bean
  public Module taskVersionIdJackson2Module() {
    SimpleModule module = new SimpleModule("TaskVersionIdJackson2Module");
    module.addSerializer(TaskVersionId.class, new StdSerializer<>(TaskVersionId.class) {
      @Override
      public void serialize(TaskVersionId value, JsonGenerator gen, SerializerProvider provider) throws IOException {
        gen.writeString(value.getId().toString() + "-" + value.getVersion());
      }
    });
    module.addDeserializer(TaskVersionId.class, new StdDeserializer<>(TaskVersionId.class) {
      @Override
      public TaskVersionId deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
        String val = p.getValueAsString();
        int idx = StringUtils.lastIndexOf(val, '-');
        return new TaskVersionId(
          UUID.fromString(StringUtils.substring(val, 0, idx)),
          Long.parseLong(StringUtils.substring(val, idx + 1))
        );
      }
    });
    return module;
  }

}
