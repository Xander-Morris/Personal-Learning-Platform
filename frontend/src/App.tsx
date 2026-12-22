import { useQuery } from '@tanstack/react-query'
import { Route, Routes } from 'react-router'
import { fetchCurrentUser } from './api/users.ts'
import AuthPage from './auth/AuthPage.tsx'
import Layout from './Layout.tsx'
import SettingsPage from './settings/SettingsPage.tsx'
import TodayPage from './today/TodayPage.tsx'
import TopicPage from './topics/TopicPage.tsx'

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
          <Route path="/" element={<TodayPage />} />
          <Route path="/topics/:topicId" element={<TopicPage />} />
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
