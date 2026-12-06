package com.example.hrms.common.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class AuthenticationRequest {
    @NotBlank
    @Email(message = "EMAIL_INVALID")
    String username; // = employee email

    @NotBlank
    @Size(min = 8, max = 100, message = "PASSWORD_INVALID")
    String password;
}
