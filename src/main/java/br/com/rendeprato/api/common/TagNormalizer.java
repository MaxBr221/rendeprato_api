package br.com.rendeprato.api.common;

import java.util.Arrays;
import java.util.Collection;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Normalizacao deterministica de tags de restricao alimentar e nutricional.
 */
public final class TagNormalizer {

    private TagNormalizer() {
    }

    public static Set<String> normalize(Collection<String> rawTags) {
        if (rawTags == null || rawTags.isEmpty()) {
            return Set.of();
        }
        return rawTags.stream()
                .flatMap(TagNormalizer::parseStream)
                .collect(Collectors.toUnmodifiableSet());
    }

    public static Stream<String> parseStream(String raw) {
        if (raw == null || raw.isBlank()) {
            return Stream.empty();
        }
        return Arrays.stream(raw.split(","))
                .map(tag -> tag.trim().toLowerCase(Locale.ROOT))
                .filter(tag -> !tag.isEmpty());
    }
}
