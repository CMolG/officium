package com.javadaba.contexts.officium.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import org.junit.jupiter.api.Test;

class DocExportLinksTest {

    private static final Set<String> PAGES = Set.of("guides/setup", "guides/setup/linux", "guides/intro");
    private static final Set<String> FILES = Set.of("guides/setup/linux/_files/diagram.png");

    private static String rewrite(String page, String body) {
        return DocExportLinks.rewrite(page, body, PAGES, FILES);
    }

    @Test
    void aFileOfThePageBecomesItsPathInTheArchive() {
        assertThat(rewrite("guides/setup/linux", "![d](doc://guides/setup/linux/_files/diagram.png)"))
                .isEqualTo("![d](linux/_files/diagram.png)");
    }

    @Test
    void aLinkToAnotherPageOfTheArchiveIsARelativeMarkdownPath() {
        assertThat(rewrite("guides/setup/linux", "see [intro](doc://guides/intro) and [setup](doc://guides/setup#top)"))
                .isEqualTo("see [intro](../intro.md) and [setup](../setup.md#top)");
        assertThat(rewrite("guides/intro", "[l](doc://guides/setup/linux)")).isEqualTo("[l](setup/linux.md)");
    }

    @Test
    void aPageOutsideTheArchiveOrAFileThatIsNotThereStaysADocLink() {
        String body = "[x](doc://other/page) ![y](doc://other/page/_files/a.png) ![z](doc://guides/intro/_files/gone.png)";
        assertThat(rewrite("guides/intro", body)).isEqualTo(body);
    }

    @Test
    void codeIsLeftAsWritten() {
        String body = "`doc://guides/intro` and\n```\ndoc://guides/intro\n```\n[a](doc://guides/intro)";
        assertThat(rewrite("guides/setup", body))
                .isEqualTo("`doc://guides/intro` and\n```\ndoc://guides/intro\n```\n[a](intro.md)");
    }

    @Test
    void aTopLevelPageReachesDeepFilesWithoutDotDots() {
        assertThat(DocExportLinks.relative("", "a/b.md")).isEqualTo("a/b.md");
        assertThat(DocExportLinks.relative("a/b", "a/c/d.md")).isEqualTo("../c/d.md");
    }
}
