import { useQuery } from '@tanstack/react-query'
import { Route, Routes } from 'react-router'
import { fetchCurrentUser } from './api/users.ts'
import AuthPage from './auth/AuthPage.tsx'
import CoursePage from './courses/CoursePage.tsx'
import HomePage from './home/HomePage.tsx'
import Layout from './Layout.tsx'
import SettingsPage from './settings/SettingsPage.tsx'

export default function App() {
  const { data: user, error, refetch } = useQuery({
    queryKey: ['me'],
    queryFn: fetchCurrentUser,
    retry: false,
  })

  if (user) {
    return (
      <Layout user={user}>
        <Routes>
          <Route path="/" element={<HomePage user={user} />} />
          <Route path="/classes/:courseId/:section?" element={<CoursePage />} />
          <Route path="/settings" element={<SettingsPage />} />
          <Route path="*" element={<h1 className="text-3xl font-semibold tracking-tight">Page not found</h1>} />
        </Routes>
      </Layout>
    )
  }
  if (user === null) return <AuthPage />
  if (!error) return null

  return (
    <main className="mx-auto max-w-md px-6 py-24">
      <p role="alert">{error.message}</p>
      <button type="button" className="button mt-6" onClick={() => refetch()}>
        Try again
      </button>
    </main>
  )
}
