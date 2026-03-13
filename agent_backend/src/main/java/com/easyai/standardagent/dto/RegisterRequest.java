package com.easyai.standardagent.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 注册请求。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RegisterRequest {

    @NotBlank(message = "username 不能为空")
    @Size(min = 4, max = 32, message = "username 长度必须在 4~32 之间")
    private String username;

    @NotBlank(message = "password 不能为空")
    @Size(min = 8, max = 32, message = "password 长度必须在 8~32 之间")
    private String password;

    @NotBlank(message = "nickname 不能为空")
    @Size(max = 64, message = "nickname 长度不能超过 64")
    private String nickname;
}
