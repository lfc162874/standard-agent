package com.easyai.standardagent.agent.query;

import com.easyai.standardagent.domain.AgentFile;
import com.easyai.standardagent.fileparse.FileParseProperties;
import com.easyai.standardagent.repository.AgentFileContentRepository;
import com.easyai.standardagent.repository.AgentFileParseResultRepository;
import com.easyai.standardagent.repository.AgentFileRepository;
import com.easyai.standardagent.repository.AgentVectorChunkRepository;
import com.easyai.standardagent.vector.VectorEmbeddingService;
import com.easyai.standardagent.vector.VectorIndexStore;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Agent Tool 执行器测试。
 */
class AgentToolExecutorTest {

    private final AgentFileRepository agentFileRepository = Mockito.mock(AgentFileRepository.class);
    private final AgentFileContentRepository agentFileContentRepository = Mockito.mock(AgentFileContentRepository.class);
    private final AgentFileParseResultRepository agentFileParseResultRepository = Mockito.mock(AgentFileParseResultRepository.class);
    private final AgentVectorChunkRepository agentVectorChunkRepository = Mockito.mock(AgentVectorChunkRepository.class);
    private final VectorEmbeddingService vectorEmbeddingService = Mockito.mock(VectorEmbeddingService.class);
    private final VectorIndexStore vectorIndexStore = Mockito.mock(VectorIndexStore.class);

    private AgentToolExecutor createExecutor() {
        FileParseProperties fileParseProperties = new FileParseProperties();
        fileParseProperties.getVector().setIndexName("standard_file_vector_index");

        AgentQueryProperties queryProperties = new AgentQueryProperties();
        queryProperties.setMaxAutoFiles(2);
        queryProperties.setToolTimeoutMs(2500);

        return new AgentToolExecutor(
            agentFileRepository,
            agentFileContentRepository,
            agentFileParseResultRepository,
            agentVectorChunkRepository,
            vectorEmbeddingService,
            vectorIndexStore,
            fileParseProperties,
            queryProperties
        );
    }

    @Test
    void shouldAutoSelectOnlyFilesWithVectorChunks() {
        AgentToolExecutor executor = createExecutor();

        AgentFile file1 = buildFile(1L, "A.pdf");
        AgentFile file2 = buildFile(2L, "B.pdf");
        AgentFile file3 = buildFile(3L, "C.pdf");
        Mockito.when(agentFileRepository.selectList(Mockito.any())).thenReturn(List.of(file1, file2, file3));
        Mockito.when(agentVectorChunkRepository.selectMaps(Mockito.any())).thenReturn(List.of(
            Map.of("file_id", 1L, "cnt", 5L),
            Map.of("file_id", 3L, "cnt", 2L)
        ));

        AgentToolResult<List<Long>> result = executor.fileSearch(100L, null);

        Assertions.assertEquals(List.of(1L, 3L), result.data());
        Assertions.assertEquals(AgentToolStatus.SUCCESS, result.trace().status());
    }

    @Test
    void shouldKeepRequestedOrderAfterManualFilter() {
        AgentToolExecutor executor = createExecutor();

        AgentFile file1 = buildFile(1L, "A.pdf");
        AgentFile file2 = buildFile(2L, "B.pdf");
        Mockito.when(agentFileRepository.selectList(Mockito.any())).thenReturn(List.of(file2, file1));

        AgentToolResult<List<Long>> result = executor.fileSearch(100L, List.of(1L, 2L, 999L));

        Assertions.assertEquals(List.of(1L, 2L), result.data());
        Assertions.assertEquals(AgentToolStatus.SUCCESS, result.trace().status());
    }

    private AgentFile buildFile(Long id, String name) {
        AgentFile file = new AgentFile();
        file.setId(id);
        file.setFileName(name);
        file.setUpdatedAt(LocalDateTime.now());
        file.setIsDeleted(0);
        return file;
    }
}
