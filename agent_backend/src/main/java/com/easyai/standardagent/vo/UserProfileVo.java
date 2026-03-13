package com.easyai.standardagent.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 当前登录用户信息。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserProfileVo {

    private Long id;

    private String username;

    private String nickname;

    private String roleCode;
}
