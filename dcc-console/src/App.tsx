import { Navigate, Route, Routes } from 'react-router-dom'
import { Layout } from './components/Layout'
import SearchPage from './pages/search/SearchPage'
import ConceptsPage from './pages/concepts/ConceptsPage'
import ConceptDetailPage from './pages/concepts/ConceptDetailPage'
import DictionariesPage from './pages/dictionaries/DictionariesPage'
import DictionaryDetailPage from './pages/dictionaries/DictionaryDetailPage'
import EntitiesPage from './pages/entities/EntitiesPage'
import EntityDetailPage from './pages/entities/EntityDetailPage'
import MaterializationsPage from './pages/materializations/MaterializationsPage'
import GeneratePage from './pages/generate/GeneratePage'
import ExportsPage from './pages/exports/ExportsPage'
import DdlScriptsPage from './pages/ddl-scripts/DdlScriptsPage'
import ImpactPage from './pages/impact/ImpactPage'
import QualityRulesPage from './pages/governance/QualityRulesPage'
import ChangeRequestsPage from './pages/governance/ChangeRequestsPage'
import AdminPage from './pages/admin/AdminPage'

export default function App() {
  return (
    <Layout>
      <Routes>
        <Route path="/" element={<Navigate to="/search" replace />} />
        <Route path="/search" element={<SearchPage />} />
        <Route path="/concepts" element={<ConceptsPage />} />
        <Route path="/concepts/:code" element={<ConceptDetailPage />} />
        <Route path="/dictionaries" element={<DictionariesPage />} />
        <Route path="/dictionaries/:code" element={<DictionaryDetailPage />} />
        <Route path="/entities" element={<EntitiesPage />} />
        <Route path="/entities/:code" element={<EntityDetailPage />} />
        <Route path="/materializations" element={<MaterializationsPage />} />
        <Route path="/generate" element={<GeneratePage />} />
        <Route path="/exports" element={<ExportsPage />} />
        <Route path="/ddl-scripts" element={<DdlScriptsPage />} />
        <Route path="/impact" element={<ImpactPage />} />
        <Route path="/quality-rules" element={<QualityRulesPage />} />
        <Route path="/change-requests" element={<ChangeRequestsPage />} />
        <Route path="/admin" element={<AdminPage />} />
        <Route path="*" element={<Navigate to="/search" replace />} />
      </Routes>
    </Layout>
  )
}
