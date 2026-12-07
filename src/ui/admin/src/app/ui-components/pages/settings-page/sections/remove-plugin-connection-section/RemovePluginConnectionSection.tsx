import { cmsUiText } from '../../../../../config/cmsUiText'
import { useState } from 'react'
import { dialogService } from '../../../../shared/overlays/dialog/dialogService'
import { unregisterFromChannel } from '../../../../../api/adminUiBridge'
import { Alert } from '../../../../shared/alert/Alert'
import { Button } from '../../../../shared/form/button/Button'
import { useNotifications } from '../../../../shared/notifications/notification-provider/notificationContext'

/** Long enough for the success toast to actually be visible before the
 * reload below replaces the page — the earlier bug here was reloading
 * immediately, which raced the toast off-screen before it ever rendered. */
const RELOAD_DELAY_AFTER_SUCCESS_TOAST_MS = 1500

type UnregisterWarning = {
  message: string
}

export function RemovePluginConnectionSection() {
  const [isUnregistering, setIsUnregistering] = useState(false)
  const [warning, setWarning] = useState<UnregisterWarning | null>(null)
  const { showError, showSuccess } = useNotifications()

  async function handleUnregister() {
    const confirmed = await dialogService.openDialog({
      title: cmsUiText.removePluginConnectionSectionKindText24,
      content: cmsUiText.removePluginConnectionSectionText26,
      confirmLabel: 'Remove connection',
      cancelLabel: 'Keep connection',
      tone: 'danger',
    })
    if (!confirmed) {
      return
    }

    setIsUnregistering(true)
    setWarning(null)

    try {
      const result = await unregisterFromChannel()
      // Local state is always reset by this point regardless of
      // backendRemovalWarning (see unregisterFromChannel's own contract), so
      // this page is stale either way and reloading is still correct. A
      // full success is a quick toast + short-delayed reload; a backend
      // warning is shown as a persistent alert with its own "Continue"
      // button instead, since that outcome is worth the user deliberately
      // acknowledging before the page disappears.
      if (result.backendRemovalWarning === null) {
        showSuccess(cmsUiText.removePluginConnectionSectionText49)
        window.setTimeout(() => window.location.reload(), RELOAD_DELAY_AFTER_SUCCESS_TOAST_MS)
      } else {
        setWarning({
          message:
            cmsUiText.removePluginConnectionSectionText55 +
            `${result.backendRemovalWarning} You may need to remove the channel connection manually in the vera[tag] dashboard.`,
        })
      }
    } catch (error) {
      showError(
        error instanceof Error ? error.message : cmsUiText.removePluginConnectionSectionText63,
      )
      setIsUnregistering(false)
    }
  }

  return (
    <section className="veratag-panel veratag-panel--red">
      <div className="veratag-panel__header">
        <h2 className="veratag-panel__title">
          {cmsUiText.removePluginConnectionSectionKindText72}
        </h2>
      </div>
      <div className="veratag-panel__body">
        <p className="veratag-panel__text">
          {cmsUiText.removePluginConnectionSectionText76}
          This also removes the push synchronization configuration. All locally stored vera[tag]
          {cmsUiText.removePluginConnectionSectionText78}
          {cmsUiText.removePluginConnectionSectionText79}
          just been installed.
        </p>

        <p className="veratag-panel__text veratag-panel__text--note">
          <strong>Note:</strong> Except for the push synchronization configuration, this action does
          {cmsUiText.removePluginConnectionSectionText85}
          {cmsUiText.removePluginConnectionSectionText86}
          configure a new Pull Synchronization API Key.
        </p>

        {warning ? (
          <Alert label="Partially removed" tone="warning">
            {warning.message}
          </Alert>
        ) : null}
        <div className="veratag-settings-actions veratag-settings-actions--end">
          {warning ? (
            <Button
              buttonText="Continue"
              color="red"
              onClick={() => window.location.reload()}
              variant="outlined"
            />
          ) : (
            <Button
              buttonText={
                isUnregistering ? 'Removing...' : cmsUiText.removePluginConnectionSectionKindText105
              }
              color="red"
              disabled={isUnregistering}
              onClick={() => void handleUnregister()}
              variant="outlined"
            />
          )}
        </div>
      </div>
    </section>
  )
}
