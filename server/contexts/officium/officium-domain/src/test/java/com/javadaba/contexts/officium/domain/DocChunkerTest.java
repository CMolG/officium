package com.javadaba.contexts.officium.domain;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DocChunkerTest {

    @Test
    void aPageSplitsAtItsH2AndH3HeadingsAndEachChunkKeepsItsAnchor() {
        String body = "Intro text.\n\n## Install\nRun it.\n\n### Docker\nUse compose.\n\n## FAQ\nAsk away.\n";

        List<DocChunker.Chunk> chunks = DocChunker.split(body);

        assertThat(chunks).extracting(DocChunker.Chunk::anchor)
                .containsExactly("", "install", "docker", "faq");
        assertThat(chunks).extracting(DocChunker.Chunk::heading)
                .containsExactly("", "Install", "Docker", "FAQ");
        assertThat(chunks.get(2).text()).contains("Use compose.").doesNotContain("Ask away.");
    }

    @Test
    void frontmatterAndFencedCodeNeverMakeASection() {
        String body = "---\ntype: how-to\n---\n## Real\ntext\n```\n## not a heading\n```\n";

        assertThat(DocChunker.split(body)).extracting(DocChunker.Chunk::heading).containsExactly("Real");
    }

    @Test
    void aSectionOverTheCapIsCutOnParagraphsAndSharesItsAnchor() {
        String paragraph = "word ".repeat(100).strip();
        String body = "## Long\n" + String.join("\n\n", paragraph, paragraph, paragraph, paragraph);

        List<DocChunker.Chunk> chunks = DocChunker.split(body);

        assertThat(chunks).hasSizeGreaterThan(1).allSatisfy(chunk -> {
            assertThat(chunk.anchor()).isEqualTo("long");
            assertThat(chunk.text().length()).isLessThanOrEqualTo(DocChunker.MAX_CHARS);
        });
    }

    @Test
    void duplicateHeadingsGetNumberedAnchorsAndABlankPageHasNoChunks() {
        assertThat(DocChunker.split("## A\nx\n## A\ny")).extracting(DocChunker.Chunk::anchor)
                .containsExactly("a", "a-1");
        assertThat(DocChunker.split(" \n")).isEmpty();
        assertThat(DocChunker.split(null)).isEmpty();
    }
}
