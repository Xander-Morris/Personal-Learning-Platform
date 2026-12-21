import { useMutation, useQueryClient } from '@tanstack/react-query'
import { logOut, type User } from '../api/users.ts'

export default function HomePage({ user }: { user: User }) {
  const queryClient = useQueryClient()
  const logout = useMutation({
    mutationFn: logOut,
    onSuccess: () => queryClient.setQueryData(['me'], null),
  })

  return (
    <div className="mx-auto max-w-5xl px-6">
      <header className="flex flex-wrap items-center justify-between gap-x-6 gap-y-2 py-5">
        <p className="font-semibold">Personal Learning Platform</p>
        <div className="flex items-center gap-5">
          <span className="text-ink-soft">{user.email}</span>
          <button type="button" className="link" disabled={logout.isPending} onClick={() => logout.mutate()}>
            Log out
          </button>
        </div>
      </header>
      <main className="py-16">
        <h1 className="text-4xl font-semibold tracking-tight">{`Welcome, ${user.firstName}`}</h1>
        <p className="mt-4 max-w-prose text-lg text-ink-soft">
          Your account is ready. Course materials you add will show up here.
        </p>
        {logout.error && (
          <p role="alert" className="mt-6 text-danger">
            {logout.error.message}
          </p>
        )}
      </main>
    </div>
  )
}
