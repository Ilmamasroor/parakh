import { Route, Routes } from 'react-router-dom'
import Layout from './Layout'
import Home from '../pages/patient/Home'
import Estimate from '../pages/patient/Estimate'
import Assistant from '../pages/patient/Assistant'
import Plans from '../pages/patient/Plans'
import PlanDetail from '../pages/patient/PlanDetail'
import Profile from '../pages/patient/Profile'
import AdminDashboard from '../pages/admin/AdminDashboard'
import AdminServices from '../pages/admin/AdminServices'
import AdminFacility from '../pages/admin/AdminFacility'
import Placeholder from '../components/Placeholder'
import BillCheck from '../pages/patient/BillCheck'
import Login from '../pages/auth/Login'
import Report from '../pages/patient/Report'

// Owners as in docs/design-pack.md "Team roles (final)". Replace each Placeholder with the real page.
export default function App() {
  return (
    <Routes>
      <Route element={<Layout />}>
        <Route path="/" element={<Home />} />
        <Route path="/assistant" element={<Assistant />} />
        <Route path="/discover" element={<Placeholder title="Discover" owner="Mubashshira" route="/discover" notes="Leaflet map + list, Hospitals | Doctors toggle, filters: specialty, distance, category, PM-JAY, Treatment, Budget" />} />
        <Route path="/facility/:id" element={<Placeholder title="Facility" owner="Mubashshira" route="/facility/:id" notes="services with price ranges, doctors, PM-JAY flag, synthetic label, Add to compare" />} />
        <Route path="/compare" element={<Placeholder title="Compare" owner="Mubashshira" route="/compare" notes="2–3 facilities, preference sliders, rank + reason" />} />
        <Route path="/estimate" element={<Estimate />} />
        <Route path="/bill-check" element={<BillCheck />} />
        <Route path="/plans" element={<Plans />} />
        <Route path="/plans/:id" element={<PlanDetail />} />
        <Route path="/profile" element={<Profile />} />
        <Route path="/report" element={<Report />} />
        <Route path="/login" element={<Login />} />
        <Route path="/admin" element={<AdminDashboard />} />
        <Route path="/admin/services" element={<AdminServices />} />
        <Route path="/admin/facility" element={<AdminFacility />} />
        <Route path="*" element={<Placeholder title="Not found" owner="—" route="*" notes="—" />} />
      </Route>
    </Routes>
  )
}





