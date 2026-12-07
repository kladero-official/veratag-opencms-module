package com.kladero.veratag.opencms.model;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

public record ContentQuery(
        String searchText,
        List<String> contentTypes,
        List<String> disclosureTypes,
        List<String> pageUrls,
        Optional<Boolean> disclosed,
        List<IssueFilter> issueImpacts,
        ContentSort sortBy,
        SortDirection sortDir,
        int pageNumber,
        int pageSize) {
    public ContentQuery {
        Objects.requireNonNull(searchText);
        contentTypes = List.copyOf(contentTypes);
        disclosureTypes = List.copyOf(disclosureTypes);
        pageUrls = List.copyOf(pageUrls);
        Objects.requireNonNull(disclosed);
        issueImpacts = List.copyOf(issueImpacts);
        Objects.requireNonNull(sortBy);
        Objects.requireNonNull(sortDir);
        if (pageNumber < 1 || pageSize < 1 || pageSize > 100)
            throw new ModelFailure("invalid_paging", 400, "Invalid page size or number.");
    }
}
