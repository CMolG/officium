package com.javadaba.contexts.officium.application.mcp;

import com.javadaba.contexts.officium.application.ProjectSharingSettings;
import com.javadaba.contexts.officium.application.SharedWork;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;

/**
 * What a project's viewers may see, as one registry dependency (JAVA-1929): its sharing switch and the live work
 * read through it. The working reads were split out of the registry and never wired back (card://JAVA-2714).
 */
@Singleton
public final class SharingReads {

    private final ProjectSharingSettings settings;
    private final SharedWork work;

    @Inject
    public SharingReads(ProjectSharingSettings settings, SharedWork work) {
        this.settings = settings;
        this.work = work;
    }

    ProjectSharingSettings settings() {
        return settings;
    }

    SharedWork work() {
        return work;
    }
}
