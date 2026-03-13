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
 * 标准元数据同步表实体。
 * 对应文档要求的数据来源表 drms_standard_middle_sync。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@TableName("drms_standard_middle_sync")
public class StandardMetaSync {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String a001;

    private String a100;

    private String a100sim;

    private String a298;

    private String a301;

    private String a302;

    private String a104cn;

    private String a101;

    private String a205;

    private String a200;

    private String a203;

    private String a330;

    private String a461;

    private String a462;

    private String a502;

    private String a800;

    private String a825cn;

    private String a826cn;

    @TableField("update_time")
    private LocalDateTime updateTime;

    @TableField("is_deleted")
    private Integer isDeleted;
}
