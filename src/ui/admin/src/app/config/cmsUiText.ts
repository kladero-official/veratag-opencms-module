export type CmsUiText = {
  readonly appKindText109: string
  readonly appKindText126: string
  readonly appKindText53: string
  readonly appKindText65: string
  readonly appKindText99: string
  readonly contentOverviewSectionText799: string
  readonly contentOverviewSectionText805: string
  readonly documentTitle: string
  readonly latestPullSynchronizationSectionText128: string
  readonly latestPullSynchronizationSectionText135: string
  readonly latestPullSynchronizationSectionText185: string
  readonly latestPushSynchronizationSectionText141: string
  readonly overviewVeratagChannelSectionKindText21: string
  readonly overviewVeratagChannelSectionText20: string
  readonly pullSynchronizationConfigurationSectionText112: string
  readonly pullSynchronizationConfigurationSectionText90: string
  readonly pullSynchronizationConfigurationSectionText97: string
  readonly pushSynchronizationConfigurationSectionKindText83: string
  readonly pushSynchronizationConfigurationSectionText81: string
  readonly pushSynchronizationConfigurationSectionText89: string
  readonly removePluginConnectionSectionKindText105: string
  readonly removePluginConnectionSectionKindText24: string
  readonly removePluginConnectionSectionKindText72: string
  readonly removePluginConnectionSectionText26: string
  readonly removePluginConnectionSectionText49: string
  readonly removePluginConnectionSectionText55: string
  readonly removePluginConnectionSectionText63: string
  readonly removePluginConnectionSectionText76: string
  readonly removePluginConnectionSectionText78: string
  readonly removePluginConnectionSectionText79: string
  readonly removePluginConnectionSectionText85: string
  readonly removePluginConnectionSectionText86: string
  readonly renderScriptStatusSectionText74: string
  readonly renderScriptStatusSectionText81: string
  readonly setupAction: string
  readonly setupRequiredSectionText24: string
  readonly setupRequiredSectionText26: string
  readonly setupTitle: string
  readonly sitePreferredExplanation: string
  readonly verificationExplanation: string
  readonly verificationFileConfigurationSectionText124: string
  readonly verificationFileConfigurationSectionText144: string
  readonly verificationFileConfigurationSectionText154: string
  readonly verificationFileConfigurationSectionText170: string
  readonly visitorDisclosureLanguageConfigurationSectionText153: string
  readonly visitorDisclosureLanguageConfigurationSectionText167: string
  readonly welcomeToVeratagSectionKindText23: string
  readonly welcomeToVeratagSectionText16: string
  readonly welcomeToVeratagSectionText20: string
  readonly welcomeToVeratagSectionText22: string
  readonly welcomeToVeratagSectionText25: string
  readonly welcomeToVeratagSectionText31: string
}

export const cmsUiText: CmsUiText = {
  appKindText109: "Unable to verify module compatibility",
  appKindText126: "This module version is no longer supported. Please update.",
  appKindText53: "The module compatibility status could not be determined.",
  appKindText65: "Could not check module compatibility.",
  appKindText99: "Checking module compatibility",
  contentOverviewSectionText799: "registered in the local database of the vera[tag] OpenCms module. These items are kept",
  contentOverviewSectionText805: "The local database of the vera[tag] OpenCms module currently contains",
  documentTitle: "vera[tag] OpenCms | Kladero",
  latestPullSynchronizationSectionText128: "The vera[tag] OpenCms module regularly retrieves data from the vera[tag] platform (e.g.,",
  latestPullSynchronizationSectionText135: "OpenCms module with the vera[tag] platform. Please configure a Pull Synchronization",
  latestPullSynchronizationSectionText185: "The vera[tag] OpenCms module will perform the next pull synchronization at",
  latestPushSynchronizationSectionText141: "OpenCms module, which updates its local database to keep the synchronized data up to",
  overviewVeratagChannelSectionKindText21: "the vera[tag] module.",
  overviewVeratagChannelSectionText20: "Below are the details registered on the vera[tag] platform for this OpenCms site running",
  pullSynchronizationConfigurationSectionText112: "OpenCms module will begin synchronizing with the vera[tag] platform at regular intervals",
  pullSynchronizationConfigurationSectionText90: "OpenCms module to securely retrieve the channel’s data from the vera[tag] platform. Once",
  pullSynchronizationConfigurationSectionText97: "used by the vera[tag] OpenCms module to retrieve data from the vera[tag] platform.",
  pushSynchronizationConfigurationSectionKindText83: "module, enabling live updates when channel data changes. Unlike pull synchronization, push",
  pushSynchronizationConfigurationSectionText81: "A Push Synchronization API Key is unique to a specific vera[tag] OpenCms module",
  pushSynchronizationConfigurationSectionText89: "The vera[tag] platform pushes data to this OpenCms site at the following URL and",
  removePluginConnectionSectionKindText105: "Remove module connection",
  removePluginConnectionSectionKindText24: "Remove module connection?",
  removePluginConnectionSectionKindText72: "Remove Module Connection to the vera[tag] Platform",
  removePluginConnectionSectionText26: "This removes the connection and push synchronization configuration, and permanently deletes all locally stored vera[tag] disclosures and API keys on this OpenCms site. The module will be reset. This cannot be undone. Data on the vera[tag] platform is not deleted, except for its push configuration.",
  removePluginConnectionSectionText49: "Successfully removed the connection between this vera[tag] OpenCms module and the vera[tag] platform, including the push synchronization configuration on the vera[tag] platform.",
  removePluginConnectionSectionText55: "The connection was successfully removed from this vera[tag] OpenCms module, but the vera[tag] platform did not confirm the corresponding removal. No data was removed from the vera[tag] platform. ",
  removePluginConnectionSectionText63: ": 'Failed to remove the connection from this vera[tag] OpenCms module.',",
  removePluginConnectionSectionText76: "Remove the connection between this vera[tag] OpenCms module and the vera[tag] platform.",
  removePluginConnectionSectionText78: "data, including AI content disclosures and API keys, will be deleted from this OpenCms",
  removePluginConnectionSectionText79: "site, and the vera[tag] OpenCms module will be reset to its initial state, as if it had",
  removePluginConnectionSectionText85: "not delete any data from the vera[tag] platform. It only removes this OpenCms site's",
  removePluginConnectionSectionText86: "local connection and associated data. To reconnect the vera[tag] OpenCms module,",
  renderScriptStatusSectionText74: "OpenCms module also stores the vera[tag] render engine locally. The render engine is",
  renderScriptStatusSectionText81: "vera[tag] OpenCms module.",
  setupAction: "Check module setup",
  setupRequiredSectionText24: "The vera[tag] OpenCms module is not fully configured because no API key for connecting",
  setupRequiredSectionText26: "OpenCms site and the vera[tag] platform, follow the setup instructions on the vera[tag]",
  setupTitle: "Module setup",
  sitePreferredExplanation: "Serves AI content disclosures in the primary language of this OpenCms website.",
  verificationExplanation: "The module serves the verification file at the public website’s well-known address.",
  verificationFileConfigurationSectionText124: "administrative access to the OpenCms site.",
  verificationFileConfigurationSectionText144: "To connect this OpenCms site to the vera[tag] platform, vera[tag] must verify that",
  verificationFileConfigurationSectionText154: "vera[tag] OpenCms module automatically create the required file under",
  verificationFileConfigurationSectionText170: "continue to have administrative access to the OpenCms site.",
  visitorDisclosureLanguageConfigurationSectionText153: "Serves AI content disclosures in your OpenCms site's",
  visitorDisclosureLanguageConfigurationSectionText167: "when the disclosure information is not available in the OpenCms site’s primary language.",
  welcomeToVeratagSectionKindText23: "vera[tag] platform, the module continuously synchronizes the AI content disclosures",
  welcomeToVeratagSectionText16: "Welcome aboard! The vera[tag] OpenCms module connects your OpenCms site to the",
  welcomeToVeratagSectionText20: "How the vera[tag] OpenCms Module Works",
  welcomeToVeratagSectionText22: "Once you connect the vera[tag] OpenCms module to the corresponding channel in the",
  welcomeToVeratagSectionText25: "vera[tag] OpenCms module either periodically pulls the latest AI content disclosure data",
  welcomeToVeratagSectionText31: "When a visitor requests a page on your site, the vera[tag] OpenCms module delivers the",
}
