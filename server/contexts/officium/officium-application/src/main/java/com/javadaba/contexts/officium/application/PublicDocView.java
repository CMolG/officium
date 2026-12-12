package com.javadaba.contexts.officium.application;

import java.time.Instant;
import java.util.List;

/**
 * What a public link shows (JAVA-807, contract §8.7): the title, the cleaned body, the last edit and the
 * page's own files. No author, no comments, no history, no ids and no other page.
 */
public record PublicDocView(String title, String body, Instant updatedAt, List<File> files) {

    public record File(String name, String contentType) {
    }
}
