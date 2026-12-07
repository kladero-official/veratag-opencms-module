import { loadVeratagAdminConfig } from './app/config/loadVeratagAdminConfig'
import { cmsUiText } from './app/config/cmsUiText'
import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import './index.css'
import App from './App.tsx'

const rootElement = document.getElementById('veratag-admin-root')

if (rootElement !== null) {
  try {
    loadVeratagAdminConfig()
    document.title = cmsUiText.documentTitle
  } catch (error) {
    rootElement.textContent =
      error instanceof Error ? error.message : 'Administration initialization failed.'
    throw error
  }
  createRoot(rootElement).render(
    <StrictMode>
      <App />
    </StrictMode>,
  )
}
