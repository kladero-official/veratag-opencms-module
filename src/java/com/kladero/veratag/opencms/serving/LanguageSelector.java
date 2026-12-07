package com.kladero.veratag.opencms.serving;

import com.kladero.veratag.opencms.model.*;
import java.util.*;
import java.util.regex.Pattern;

public final class LanguageSelector {
    private static final List<String> REQUIRED =
            List.of("disclosure_acronym", "disclosure_label", "disclosure_message");
    private static final Pattern QUALITY =
            Pattern.compile("(?:0(?:\\.[0-9]{0,3})?|1(?:\\.0{0,3})?)");

    private record Preference(String tag, double quality) {}

    public List<String> candidates(
            PreferredMode mode, String acceptLanguage, Optional<String> nativeLocale) {
        if (mode == PreferredMode.server_preferred) {
            return nativeLocale
                    .map(String::trim)
                    .filter(v -> !v.isEmpty())
                    .map(v -> List.of(v.replace('_', '-')))
                    .orElse(List.of());
        }
        var result = new ArrayList<Preference>();
        for (String part : acceptLanguage.split(",", -1)) {
            String[] fields = part.trim().split(";", -1);
            String tag = fields[0].trim().replace('_', '-');
            if (!normalize(tag).matches("[a-z]{2,8}(-[a-z0-9]{1,8})*") || fields.length > 2)
                continue;
            double quality = 1;
            if (fields.length == 2) {
                String q = fields[1].trim();
                if (!q.regionMatches(true, 0, "q=", 0, 2)
                        || !QUALITY.matcher(q.substring(2)).matches()) continue;
                quality = Double.parseDouble(q.substring(2));
            }
            if (quality > 0) result.add(new Preference(tag, quality));
        }
        result.sort(Comparator.comparingDouble(Preference::quality).reversed());
        var seen = new HashSet<String>();
        return result.stream()
                .map(Preference::tag)
                .filter(tag -> seen.add(normalize(tag)))
                .toList();
    }

    private static String normalize(String s) {
        return s.trim().replace('_', '-').toLowerCase(Locale.ROOT);
    }

    private static String base(String s) {
        return normalize(s).split("-", 2)[0];
    }

    private static List<String> keys(Collection<String> available, String requested) {
        var keys = new LinkedHashSet<String>();
        if (available.contains(requested)) keys.add(requested);
        available.stream()
                .filter(k -> normalize(k).equals(normalize(requested)))
                .forEach(keys::add);
        if (normalize(requested).equals(base(requested))) return List.copyOf(keys);
        if (available.contains(base(requested))) keys.add(base(requested));
        available.stream().filter(k -> normalize(k).equals(base(requested))).forEach(keys::add);
        available.stream().filter(k -> base(k).equals(base(requested))).forEach(keys::add);
        return List.copyOf(keys);
    }

    private Optional<String> resolve(
            SlotValue slot, String language, Map<String, DisclosureTextTemplate> templates) {
        return switch (slot) {
            case CustomSlotText t -> Optional.of(t.custom());
            case TemplateSlotRef ref ->
                    Optional.ofNullable(templates.get(ref.templateRef()))
                            .flatMap(
                                    template ->
                                            Optional.ofNullable(template.texts().get(language)));
        };
    }

    private Map<String, Map<String, String>> byLanguage(
            DisclosureConfiguration configuration, Map<String, DisclosureTextTemplate> templates) {
        var resolved = new TreeMap<String, Map<String, String>>();
        for (var entry : configuration.slots().entrySet()) {
            for (var translation : entry.getValue().entrySet()) {
                String language = translation.getKey();
                resolve(translation.getValue(), language, templates)
                        .ifPresent(
                                text ->
                                        resolved.computeIfAbsent(
                                                        language, ignored -> new LinkedHashMap<>())
                                                .put(entry.getKey(), text));
            }
        }
        return resolved;
    }

    private Optional<ResolvedDisclosureText> match(
            Map<String, Map<String, String>> translations, String requested) {
        for (String language : keys(translations.keySet(), requested)) {
            var slots = translations.get(language);
            if (slots == null) {
                continue;
            }
            if (REQUIRED.stream()
                    .allMatch(key -> slots.containsKey(key) && !slots.get(key).isBlank())) {
                return Optional.of(new ResolvedDisclosureText(language, slots));
            }
        }
        return Optional.empty();
    }

    public Optional<ResolvedDisclosureText> select(
            DisclosureConfiguration config,
            Map<String, DisclosureTextTemplate> templates,
            List<String> candidates,
            String fallback) {
        var translations = byLanguage(config, templates);
        var required = match(translations, fallback);
        if (required.isEmpty()) return Optional.empty();
        for (String candidate : candidates) {
            var chosen = match(translations, candidate);
            if (chosen.isPresent()) return chosen;
        }
        return required;
    }
}
