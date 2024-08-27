package com.transferwise.autotransfer.model;

import com.transferwise.account.interfaces.ErrorResponse;
import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class CreateReceiveOnlyAccountError {
    private String message;
    private List<FieldValidationError> fieldValidationErrors;

    public static CreateReceiveOnlyAccountError from(ErrorResponse errorResponse) {
        var builder = CreateReceiveOnlyAccountError.builder();

        if (errorResponse.getErrors() != null) {
            builder.fieldValidationErrors(
                errorResponse.getErrors().stream()
                    .map(FieldValidationError::from)
                    .toList()
            );
        }

        return builder.build();
    }

    @Data
    @Builder
    public static class FieldValidationError {
        private String path;
        private String code;

        public static FieldValidationError from(ErrorResponse.Error error) {
            return FieldValidationError.builder()
                .path(error.getPath())
                .code(error.getCode())
                .build();
        }
    }
}
