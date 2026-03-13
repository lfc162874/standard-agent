package com.easyai.standardagent.service;

import com.easyai.standardagent.common.enums.ErrorCode;
import com.easyai.standardagent.config.AuthenticatedUser;
import com.easyai.standardagent.domain.VectorBuildTask;
import com.easyai.standardagent.domain.VectorIndexVersion;
import com.easyai.standardagent.dto.VectorAliasSwitchRequest;
import com.easyai.standardagent.dto.VectorBuildRequest;
import com.easyai.standardagent.exception.BusinessException;
import com.easyai.standardagent.repository.ClauseRepository;
import com.easyai.standardagent.repository.StandardMetaSyncRepository;
import com.easyai.standardagent.repository.VectorBuildTaskRepository;
import com.easyai.standardagent.repository.VectorIndexVersionRepository;
import com.easyai.standardagent.service.impl.VectorMaintenanceServiceImpl;
import com.easyai.standardagent.vector.ChunkProcessor;
import com.easyai.standardagent.vector.VectorEmbeddingService;
import com.easyai.standardagent.vector.VectorIndexStore;
import com.easyai.standardagent.vector.VectorProperties;
import com.easyai.standardagent.vector.VectorSemanticAssembler;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.kafka.core.KafkaTemplate;

import java.time.LocalDateTime;
import java.util.concurrent.CompletableFuture;

/**
 * 向量维护服务单元测试。
 */
class VectorMaintenanceServiceImplTest {

    private final VectorBuildTaskRepository vectorBuildTaskRepository = Mockito.mock(VectorBuildTaskRepository.class);
    private final VectorIndexVersionRepository vectorIndexVersionRepository = Mockito.mock(VectorIndexVersionRepository.class);
    private final StandardMetaSyncRepository standardMetaSyncRepository = Mockito.mock(StandardMetaSyncRepository.class);
    private final ClauseRepository clauseRepository = Mockito.mock(ClauseRepository.class);
    private final VectorEmbeddingService embeddingService = Mockito.mock(VectorEmbeddingService.class);
    private final VectorIndexStore vectorIndexStore = Mockito.mock(VectorIndexStore.class);
    private final KafkaTemplate<String, String> kafkaTemplate = Mockito.mock(KafkaTemplate.class);
    private final ObjectMapper objectMapper = new ObjectMapper();

    private VectorMaintenanceServiceImpl vectorMaintenanceService;

    @BeforeEach
    void setUp() {
        VectorProperties vectorProperties = new VectorProperties();
        vectorProperties.getIndex().setMetaPrefix("standard_meta_index_v");
        vectorProperties.getIndex().setClausePrefix("standard_clause_index_v");
        vectorProperties.getIndex().setMetaAlias("standard_meta_current");
        vectorProperties.getIndex().setClauseAlias("standard_clause_current");

        vectorMaintenanceService = new VectorMaintenanceServiceImpl(
            vectorBuildTaskRepository,
            vectorIndexVersionRepository,
            standardMetaSyncRepository,
            clauseRepository,
            new VectorSemanticAssembler(),
            new ChunkProcessor(vectorProperties),
            embeddingService,
            vectorIndexStore,
            vectorProperties,
            kafkaTemplate,
            objectMapper
        );
        Mockito.when(kafkaTemplate.send(Mockito.anyString(), Mockito.anyString(), Mockito.anyString()))
            .thenReturn(CompletableFuture.completedFuture(null));
    }

    @Test
    void shouldStartFullMetaBuildTaskSuccessfully() {
        Mockito.when(vectorIndexVersionRepository.selectOne(Mockito.any())).thenReturn(null);
        Mockito.doAnswer(invocation -> {
            VectorBuildTask task = invocation.getArgument(0);
            task.setId(100L);
            return 1;
        }).when(vectorBuildTaskRepository).insert(Mockito.any(VectorBuildTask.class));

        var result = vectorMaintenanceService.startBuild(
            new AuthenticatedUser(1L, "admin", "ADMIN"),
            new VectorBuildRequest("META", "FULL", true)
        );

        Assertions.assertNotNull(result.taskNo());
        Assertions.assertEquals("PENDING", result.status());
        Assertions.assertEquals("standard_meta_index_v1", result.targetIndexName());
        Mockito.verify(vectorBuildTaskRepository).insert(Mockito.any(VectorBuildTask.class));
        Mockito.verify(vectorIndexVersionRepository).insert(Mockito.any(VectorIndexVersion.class));
    }

    @Test
    void shouldSwitchAliasSuccessfully() {
        VectorIndexVersion targetVersion = new VectorIndexVersion();
        targetVersion.setId(10L);
        targetVersion.setIndexType("META");
        targetVersion.setIndexName("standard_meta_index_v2");
        targetVersion.setAliasName("standard_meta_current");
        targetVersion.setVersionNo(2);
        targetVersion.setStatus("READY");
        targetVersion.setIsCurrent(0);
        targetVersion.setDocCount(88L);
        targetVersion.setCreatedAt(LocalDateTime.now().minusDays(1));
        targetVersion.setUpdatedAt(LocalDateTime.now().minusHours(1));
        targetVersion.setIsDeleted(0);

        Mockito.when(vectorIndexVersionRepository.selectOne(Mockito.any())).thenReturn(targetVersion);

        var result = vectorMaintenanceService.switchAlias(
            new AuthenticatedUser(1L, "admin", "ADMIN"),
            new VectorAliasSwitchRequest("META", "standard_meta_index_v2")
        );

        Assertions.assertEquals("META", result.indexType());
        Assertions.assertEquals("standard_meta_current", result.aliasName());
        Assertions.assertEquals("standard_meta_index_v2", result.currentIndexName());
        Mockito.verify(vectorIndexStore).switchAlias("standard_meta_current", "standard_meta_index_v2");
        Mockito.verify(vectorIndexVersionRepository, Mockito.atLeastOnce()).update(Mockito.isNull(), Mockito.any());
        Mockito.verify(vectorIndexVersionRepository).updateById(Mockito.any(VectorIndexVersion.class));
    }

    @Test
    void shouldRejectNonAdminOperator() {
        BusinessException exception = Assertions.assertThrows(
            BusinessException.class,
            () -> vectorMaintenanceService.startBuild(
                new AuthenticatedUser(2L, "tom", "USER"),
                new VectorBuildRequest("META", "FULL", true)
            )
        );

        Assertions.assertEquals(ErrorCode.FORBIDDEN.getCode(), exception.getCode());
    }
}
