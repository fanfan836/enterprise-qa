package com.enterpriseqa.eval;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SealedTestSetLoaderTest {

    @Test
    void shouldLoadTenSealedCases() {
        SealedTestSetLoader loader = new SealedTestSetLoader(new ObjectMapper());
        SealedTestSetLoader.LoadedTestSet testSet = loader.load();
        assertThat(testSet.version()).isEqualTo("sealed-v1");
        assertThat(testSet.documentId()).isNotBlank();
        assertThat(testSet.cases()).hasSize(10);
        assertThat(testSet.cases().get(0).id()).isEqualTo("S01");
    }
}
