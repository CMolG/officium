package com.javadaba.contexts.officium.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class PublicDocBodyTest {

    private static String clean(String body) {
        return PublicDocBody.of(body, "guides/setup", name -> "https://api/files/" + name);
    }

    @Test
    void aMentionBecomesAnonymous() {
        assertThat(clean("Hi [@Ana](member://abc)!")).isEqualTo("Hi @member!");
    }

    @Test
    void aLinkToAnotherPageKeepsOnlyItsText() {
        assertThat(clean("See [the guide](doc://ops/guide) and [rel](other.md).")).isEqualTo("See the guide and rel.");
    }

    @Test
    void autolinksIntoTheProjectDisappear() {
        assertThat(clean("a <doc://ops/guide> b <member://x> c")).isEqualTo("a  b  c");
    }

    @Test
    void ownFilesPointAtThePublicAddressAndOthersAreDropped() {
        assertThat(clean("![i](doc://guides/setup/_files/a.png) ![j](doc://ops/x/_files/b.png)"))
                .isEqualTo("![i](https://api/files/a.png) j");
    }

    @Test
    void webLinksStay() {
        assertThat(clean("[a](https://x.dev) [b](mailto:a@b.c) [c](#top)"))
                .isEqualTo("[a](https://x.dev) [b](mailto:a@b.c) [c](#top)");
    }

    @Test
    void referenceDefinitionsIntoTheProjectAreDroppedAndWebOnesStay() {
        String body = "See [a][g] and [b][w].\n\n[g]: doc://ops/guide\n[w]: https://x.dev \"X\"\n"
                + "[m]: <member://abc>\n[f]: doc://guides/setup/_files/a.png\n";
        assertThat(clean(body)).isEqualTo("See [a][g] and [b][w].\n\n[w]: https://x.dev \"X\"\n"
                + "[f]: https://api/files/a.png\n");
    }

    @Test
    void rawHtmlAndFrontmatterPassThroughAsTextForTheRendererToEscape() {
        String body = "---\ntitle: x\n---\n<img src=\"doc://ops/x\"> [j](javascript:x)";
        assertThat(clean(body)).isEqualTo("---\ntitle: x\n---\n<img src=\"doc://ops/x\"> j");
    }

    @Test
    void aTokenIsLongRandomAndOnlyItsHashIsKept() {
        UUID id = UUID.randomUUID();
        DocPublicLink.Minted a = DocPublicLink.mint(id, id, id, Instant.now());
        DocPublicLink.Minted b = DocPublicLink.mint(id, id, id, Instant.now());
        assertThat(a.token()).hasSize(43).doesNotContain("=").isNotEqualTo(b.token());
        assertThat(a.link().tokenHash()).isEqualTo(DocPublicLink.hash(a.token())).doesNotContain(a.token());
    }
}
