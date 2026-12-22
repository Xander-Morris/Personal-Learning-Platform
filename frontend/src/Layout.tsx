import { useMutation, useQueryClient } from '@tanstack/react-query'
import type { ReactNode } from 'react'
import { Link } from 'react-router'
import { logOut, type User } from './api/users.ts'

export default function Layout({ user, children }: { user: User; children: ReactNode }) {
  const queryClient = useQueryClient()
  const logout = useMutation({
    mutationFn: logOut,
    onSuccess: () => {
      // The next person to log in must not see this account's classes.
      queryClient.removeQueries({ predicate: (query) => query.queryKey[0] !== 'me' })
      queryClient.setQueryData(['me'], null)
    },
  })

  return (
    <div className="mx-auto max-w-5xl px-6">
      <header className="flex flex-wrap items-center justify-between gap-x-6 gap-y-2 py-5">
        <Link to="/" className="font-semibold">
          Personal Learning Platform
        </Link>
        <div className="flex items-center gap-5">
          <span className="text-ink-soft">{user.email}</span>
          <Link to="/settings" className="link">
            Settings
          </Link>
          <button type="button" className="link" disabled={logout.isPending} onClick={() => logout.mutate()}>
            Log out
          </button>
        </div>
      </header>
      <main className="pt-10 pb-20">
        {logout.error && (
          <p role="alert" className="mb-6 text-danger">
            {logout.error.message}
          </p>
        )}
        {children}
      </main>
    </div>
  )
}
