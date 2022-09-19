package com.transferwise.autotransfer.client.identity;

import java.util.Optional;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

public interface IdentityClient {

  Long getUserIdByEmail(String email);

  Optional<UserDto> getUserByEmail(String email);

  @Data
  @AllArgsConstructor
  class GetUserByEmailRequest {
    private String email;
  }

  @Data
  @AllArgsConstructor
  @NoArgsConstructor
  class UserDto {
    private Long userId;
    private String email;
  }
}
