import { Route, Routes } from 'react-router-dom'
import Layout from './Layout'
import Home from '../pages/patient/Home'
import Estimate from '../pages/patient/Estimate'
import Placeholder from '../components/Placeholder'

// Owners as in docs/design-pack.md "Team roles (final)". Replace each Placeholder with the real page.
export default function App() {
  return (
    <Routes>
      <Route element={<Layout />}>
        <Route path="/" element={<Home />} />
        <Route path="/assistant" element={<Placeholder title="Assistant" owner="Muneeba" route="/assistant" notes="chat bubbles, specialty chips, mic, not-a-diagnosis line, EmergencyBanner on emergency:true" />} />
        <Route path="/discover" element={<Placeholder title="Discover" owner="Mubashshira" route="/discover" notes="Leaflet map + list, Hospitals | Doctors toggle, filters: specialty, distance, category, PM-JAY, Treatment, Budget" />} />
        <Route path="/facility/:id" element={<Placeholder title="Facility" owner="Mubashshira" route="/facility/:id" notes="services with price ranges, doctors, PM-JAY flag, synthetic label, Add to compare" />} />
        <Route path="/compare" element={<Placeholder title="Compare" owner="Mubashshira" route="/compare" notes="2–3 facilities, preference sliders, rank + reason" />} />
        <Route path="/estimate" element={<Estimate />} />
        <Route path="/bill-check" element={<Placeholder title="Bill check" owner="Shariba" route="/bill-check" notes="upload → Tesseract.js → editable lines → POST /bill-checks → status table + questions" />} />
        <Route path="/plans" element={<Placeholder title="Plans" owner="Muneeba" route="/plans" notes="list of plans, budget vs spent" />} />
        <Route path="/plans/:id" element={<Placeholder title="Plan detail" owner="Muneeba" route="/plans/:id" notes="steps, expenses, reminders, review card" />} />
        <Route path="/profile" element={<Placeholder title="Profile" owner="Muneeba" route="/profile" notes="consent, home city, PM-JAY card, delete my data" />} />
        <Route path="/report" element={<Placeholder title="Report summary (stretch)" owner="Shariba" route="/report" notes="upload sample report → OCR → POST /reports/summarize" />} />
        <Route path="/login" element={<Placeholder title="Login" owner="Muneeba" route="/login" notes="email + password, demo accounts" />} />
        <Route path="/admin" element={<Placeholder title="Admin dashboard" owner="Shariba" route="/admin" notes="my facility, number of services, last price update" />} />
        <Route path="/admin/services" element={<Placeholder title="Admin: services" owner="Shariba" route="/admin/services" notes="price table add/edit/delete, availability, audit trail" />} />
        <Route path="/admin/facility" element={<Placeholder title="Admin: facility" owner="Shariba" route="/admin/facility" notes="facility details, specialties, availability flags" />} />
        <Route path="*" element={<Placeholder title="Not found" owner="—" route="*" notes="—" />} />
      </Route>
    </Routes>
  )
}
