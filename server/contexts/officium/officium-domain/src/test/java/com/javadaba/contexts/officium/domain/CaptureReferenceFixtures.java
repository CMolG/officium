package com.javadaba.contexts.officium.domain;

import java.util.stream.Stream;

/** card://JAVA-2848: both review exits share capture syntax and destination identities. */
final class CaptureReferenceFixtures {

    private CaptureReferenceFixtures() {
    }

    static Stream<String> duplicates() {
        return Stream.of(
                "shared-1512x860-390x844.png",
                "1512x860 shared.png, 390x844 shared.png",
                "[1512x860](shared.png), [390x844](shared.png)",
                "1512x860 `shared.png`; 390x844 `shared.png`",
                "`1512x860` shared.png, `390x844` shared.png",
                "1512x860 `laptop` shared.png, 390x844 `phone` shared.png",
                "[1512x860](captures/(new)/shared.png), [390x844](captures/(new)/shared.png)",
                "1512x860 `captures/(new)/shared.png`, [390x844](captures/(new)/shared.png)",
                "[1512x860](shared.png \"laptop\"), [390x844](shared.png \"phone\")",
                "[1512x860](<shared.png>), 390x844 `shared.png`",
                "[1512x860](shared.png), 390x844 (shared.png)",
                "1512x860 `folder with spaces/shared.png`, 390x844 `folder with spaces/shared.png`",
                "[1512x860](<folder with spaces/shared.png> \"laptop\"), 390x844 `folder with spaces/shared.png`",
                "[1512x860](shared.png), 390x844 <shared.png>.",
                "[1512x860](shared.png \"laptop (notes.png\"), [390x844](shared.png 'phone )notes.png')",
                "[1512x860](<captures/(new)/shared.png> \"laptop (\"), 390x844 `captures/(new)/shared.png`",
                "[1512x860](captures/(new)/shared.png), 390x844 (captures/(new)/shared.png).",
                "[1512x860](shared.png \"laptop, overview\"), [390x844](shared.png \"phone, overview\")",
                "[1512x860](shared.png 'laptop; overview'); [390x844](shared.png 'phone; overview')",
                "1512x860 `folder, one/shared.png`, 390x844 `folder, one/shared.png`",
                "1512x860 `folder; one/shared.png`; 390x844 `folder; one/shared.png`",
                "[1512x860](<folder, one/shared.png> \"laptop; overview\"), 390x844 `folder, one/shared.png`",
                "1512x860 `shared.png`\n- [390x844](shared.png \"phone, overview\"); [390x844](shared.png \"phone; overview\")",
                "[1512x860](captures/\\(new\\)/shared.png), 390x844 `captures/(new)/shared.png`",
                "[1512x860](<captures/\\(new\\)/shared.png>), 390x844 `captures/(new)/shared.png`",
                "[1512x860](captures/\\(new\\)/shared.png), [390x844](<captures/(new)/shared.png>)",
                "[1512x860](captures/shared\\!.png), 390x844 `captures/shared!.png`",
                "[1512x860](shared.png?download=1), 390x844 <shared.png?download=1>",
                "[1512x860](shared.png?download=1), 390x844 shared.png?download=1.",
                "[1512x860](shared.png?download=1), 390x844 shared.png?download=1!",
                "[1512x860](shared.png?download=1), 390x844 shared.png?download=1:",
                "[1512x860](shared.png?download=1), 390x844 (shared.png?download=1).",
                "1512x860 <shared.png?download=1>\n- 390x844 `shared.png?download=1`",
                "1512x860 `shared.png?download=1`\n  390x844 shared.png?download=1.",
                "[1512x860](captures/(new)/shared.png?view=(full)), 390x844 captures/(new)/shared.png?view=(full).",
                "1512x860 `shared.png?view=(full)`\n- 390x844 (shared.png?view=(full)).",
                "1512x860 `shared.png?caption=one,two;three`\n- 390x844 <shared.png?caption=one,two;three>",
                "[1512x860](<shared.png?download=1.>), 390x844 <shared.png?download=1.>",
                "[1512x860](shared.png?download=1), 390x844 `shared.png?download=1`");
    }

    static Stream<String> distinct() {
        return Stream.of(
                "1512x860 laptop.png, 390x844 phone.png",
                "[1512x860](laptop.png); [390x844](phone.png)",
                "1512x860 `laptop.png`\n- 390x844 `phone.png`",
                "`1512x860` laptop.png, `390x844` phone.png",
                "1512x860 `laptop` laptop.png, 390x844 `phone` phone.png",
                "[1512x860](captures/(new)/laptop.png), [390x844](captures/(new)/phone.png)",
                "1512x860 `captures/(new)/laptop.png`, 390x844 captures/(new)/phone.png",
                "1512x860 `folder with spaces/laptop.png`, 390x844 `folder with spaces/phone.png`",
                "[1512x860](laptop.png \"laptop\"), [390x844](phone.png \"phone\")",
                "[1512x860](<laptop.png>), 390x844 `phone.png`",
                "[1512x860](laptop.png), 390x844 (phone.png)",
                "[1512x860](laptop.png \"laptop (notes.png\"), [390x844](phone.png 'phone )notes.png')",
                "[1512x860](<folder with spaces/laptop.png> \"laptop\"), 390x844 `folder with spaces/phone.png`",
                "1512x860 (captures/(new)/laptop.png)., 390x844 <captures/(new)/phone.png>.",
                "[1512x860](laptop.png \"laptop, overview\"), [390x844](phone.png \"phone, overview\")",
                "[1512x860](laptop.png 'laptop; overview'); [390x844](phone.png 'phone; overview')",
                "1512x860 `folder, one/laptop.png`, 390x844 `folder, two/phone.png`",
                "1512x860 `folder; one/laptop.png`; 390x844 `folder; two/phone.png`",
                "[1512x860](<folder, one/laptop.png> \"laptop; overview\"), 390x844 `folder, two/phone.png`",
                "1512x860 `laptop.png`\n- [390x844](phone.png \"phone, overview\"); [390x844](phone.png \"phone; overview\")",
                "[1512x860](captures/\\(new\\)/laptop.png), 390x844 `captures/(new)/phone.png`",
                "[1512x860](<captures/\\(new\\)/laptop.png>), 390x844 `captures/(new)/phone.png`",
                "[1512x860](captures/\\(new\\)/laptop.png), [390x844](<captures/(new)/phone.png>)",
                "[1512x860](captures/\\(new\\)/shared.png), 390x844 `captures/\\(new\\)/shared.png`",
                "1512x860 `captures/\\(new\\)/shared.png`, 390x844 `captures/(new)/shared.png`",
                "[1512x860](laptop.png?download=1), 390x844 <phone.png?download=1>",
                "[1512x860](shared.png?download=1), 390x844 <shared.png?download=2>",
                "[1512x860](shared.png?download=1), 390x844 shared.png?download=2.",
                "[1512x860](shared.png?download=1), 390x844 shared.png?download=2!",
                "[1512x860](shared.png?download=1), 390x844 shared.png?download=2:",
                "[1512x860](shared.png?download=1), 390x844 (shared.png?download=2).",
                "1512x860 <shared.png?download=1>\n- 390x844 `shared.png?download=2`",
                "1512x860 `shared.png?download=1`\n  390x844 shared.png?download=2.",
                "[1512x860](captures/(new)/shared.png?view=(full)), 390x844 captures/(new)/shared.png?view=(small).",
                "1512x860 `shared.png?view=(full)`\n- 390x844 (shared.png?view=(small)).",
                "1512x860 `shared.png?caption=one,two;three`\n- 390x844 <shared.png?caption=one,two;four>",
                "[1512x860](shared.png?download=1), 390x844 <shared.png?download=1.>",
                "1512x860 `shared.png?download=1!`, 390x844 <shared.png?download=1>",
                "[1512x860](shared.png?download=1), 390x844 `shared.png?download=2`");
    }

    static Stream<String> labels() {
        return Stream.of(
                "1512x860 `laptop`, 390x844 `phone`",
                "`1512x860`, `390x844`",
                "1512x860 laptop, 390x844 phone",
                "1512x860 `laptop.png notes`, 390x844 `phone.png notes`");
    }
}
