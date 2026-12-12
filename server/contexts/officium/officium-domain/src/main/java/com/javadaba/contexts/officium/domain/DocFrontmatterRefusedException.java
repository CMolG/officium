package com.javadaba.contexts.officium.domain;

import java.util.List;

/** An agent write refused for breaking the frontmatter a project asked for (JAVA-2244): 400, with the findings. */
public class DocFrontmatterRefusedException extends OfficiumException {

    private final transient List<DocLint.Finding> findings;

    public DocFrontmatterRefusedException(List<DocLint.Finding> findings) {
        super("doc_frontmatter_required", "This project refuses an agent's page whose frontmatter is wrong: "
                + findings.size() + " finding(s), fix them and write again", 400);
        this.findings = List.copyOf(findings);
    }

    public List<DocLint.Finding> findings() {
        return findings;
    }
}
