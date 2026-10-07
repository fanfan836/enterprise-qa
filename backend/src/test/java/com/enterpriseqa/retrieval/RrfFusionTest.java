package com.enterpriseqa.retrieval;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RrfFusionTest {

    @Test
    void shouldPreferItemsRankedHighInBothLists() {
        List<List<String>> lists = List.of(
                List.of("a", "b", "c"),
                List.of("b", "a", "d")
        );
        List<RrfFusion.FusedHit<String>> fused = RrfFusion.fuse(lists, 60, 4);
        assertThat(fused).hasSize(4);
        assertThat(fused.get(0).item()).isIn("a", "b");
        assertThat(fused.stream().map(RrfFusion.FusedHit::item)).containsExactlyInAnyOrder("a", "b", "c", "d");
    }
}
