package com.kladero.veratag.opencms.serving;

import com.kladero.veratag.opencms.json.Wire;
import com.kladero.veratag.opencms.model.*;
import java.util.*;

public final class DisclosureAssembler {
    private final LanguageSelector languages = new LanguageSelector();
    private final PlacementResolver placements = new PlacementResolver();

    public PageDisclosure assemble(
            DisclosureSnapshot snapshot,
            PageAddress address,
            String acceptLanguage,
            Optional<String> locale) {
        if (!snapshot.languageSettings().hasBeenSynced())
            return new PageDisclosure(Optional.empty(), List.of());
        var candidates =
                languages.candidates(
                        snapshot.languageSettings().preferredMode().orElseThrow(),
                        acceptLanguage,
                        locale);
        String fallback = snapshot.languageSettings().fallbackLanguageBcp47().orElseThrow();
        var records = new ArrayList<JsonValue>();
        var renderers = new LinkedHashMap<String, RendererRequirement>();
        for (var page : snapshot.pages()) {
            if (!address.matches(PageAddress.storedUri(page.pageUrl()))) continue;
            for (var item : page.content()) {
                if (!item.shouldBeDisclosed().orElse(false)
                        || item.disclosureType().filter(v -> !v.isBlank()).isEmpty()
                        || item.configurationRef().isEmpty()) continue;
                var config = snapshot.configurations().get(item.configurationRef().get());
                if (config == null) continue;
                var text = languages.select(config, snapshot.textTemplates(), candidates, fallback);
                if (text.isEmpty()) continue;
                var resolved = new ArrayList<JsonValue>();
                for (String ref : config.placementRefs()) {
                    var p = snapshot.placements().get(ref);
                    if (p == null) continue;
                    var chosen = placements.resolve(p, text.get());
                    if (chosen.isEmpty()) continue;
                    var value = chosen.get();
                    var existing = renderers.get(value.renderer().fileName());
                    if (existing != null && !existing.equals(value.renderer())) continue;
                    renderers.putIfAbsent(value.renderer().fileName(), value.renderer());
                    resolved.add(
                            Wire.obj(
                                    Map.of(
                                            "placementName",
                                            Wire.str(value.placementName()),
                                            "placementConfigSchema",
                                            Wire.obj(
                                                    Map.of(
                                                            "schemaName",
                                                            Wire.str(value.schema().schemaName()),
                                                            "schemaVersion",
                                                            Wire.str(
                                                                    value.schema()
                                                                            .schemaVersion()))),
                                            "params",
                                            value.params())));
                }
                if (resolved.isEmpty()) continue;
                var words = text.get();
                records.add(
                        Wire.obj(
                                Map.of(
                                        "contentIdentification",
                                        Wire.obj(
                                                Map.of(
                                                        "contentId",
                                                        Wire.str(item.contentId()),
                                                        "contentType",
                                                        Wire.str(item.contentType()),
                                                        "contentHtmlTag",
                                                        Wire.str(item.contentHtmlTag()))),
                                        "disclosure",
                                        Wire.obj(
                                                Map.of(
                                                        "type",
                                                        Wire.str(item.disclosureType().get()),
                                                        "disclosureInformation",
                                                        Wire.obj(
                                                                Map.of(
                                                                        "disclosureAcronym",
                                                                        Wire.str(
                                                                                Objects
                                                                                        .requireNonNull(
                                                                                                words.slots()
                                                                                                        .get(
                                                                                                                "disclosure_acronym"))
                                                                                        .trim()),
                                                                        "disclosureLabel",
                                                                        Wire.str(
                                                                                Objects
                                                                                        .requireNonNull(
                                                                                                words.slots()
                                                                                                        .get(
                                                                                                                "disclosure_label"))
                                                                                        .trim()),
                                                                        "disclosureGeneralMessage",
                                                                        Wire.str(
                                                                                Objects
                                                                                        .requireNonNull(
                                                                                                words.slots()
                                                                                                        .get(
                                                                                                                "disclosure_message"))
                                                                                        .trim()),
                                                                        "disclosureLanguage",
                                                                        Wire.str(
                                                                                words.language()))),
                                                        "disclosurePlacements",
                                                        new JsonArray(resolved))))));
            }
        }
        return records.isEmpty()
                ? new PageDisclosure(Optional.empty(), List.of())
                : new PageDisclosure(
                        Optional.of(
                                Wire.obj(
                                        Map.of(
                                                "site",
                                                Wire.str(address.siteOrigin().toString()),
                                                "page",
                                                Wire.str(address.requestUri().toString()),
                                                "contentRecords",
                                                new JsonArray(records)))),
                        List.copyOf(renderers.values()));
    }
}
