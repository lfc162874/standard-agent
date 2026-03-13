package com.easyai.standardagent.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 会话与文件关联实体。
 * 用于保存会话上下文中实际使用过的文件范围。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@TableName("conversation_file_rel")
public class ConversationFileRel {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("conversation_id")
    private Long conversationId;

    @TableField("file_id")
    private Long fileId;

    @TableField("bind_source")
    private String bindSource;

    @TableField("created_at")
    private LocalDateTime createdAt;

    @TableField("updated_at")
    private LocalDateTime updatedAt;

    @TableField("is_deleted")
    private Integer isDeleted;
}
