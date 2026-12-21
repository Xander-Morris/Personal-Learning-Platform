import { useQuery } from '@tanstack/react-query'
import { fetchCurrentUser } from './api/users.ts'
import AuthPage from './auth/AuthPage.tsx'
import HomePage from './home/HomePage.tsx'

export default function App() {
  const { data: user, error, refetch } = useQuery({
    queryKey: ['me'],
    queryFn: fetchCurrentUser,
    retry: false,
  })

  if (user) return <HomePage user={user} />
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
