package com.sencraft.clearentity;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

final class ItemDropExclusions {
    private ItemDropExclusions() {
    }

    static Set<String> compile(List<String> exclusions) {
        return exclusions.stream().filter(Objects::nonNull)
                .map(value -> value.trim().toLowerCase(Locale.ROOT))
                .collect(Collectors.toUnmodifiableSet());
    }
}
