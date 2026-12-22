import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState, type ComponentProps, type SubmitEvent } from 'react'
import { ApiError } from '../api/client.ts'
import { createAccount, logIn, type NewUser } from '../api/users.ts'
import ConceptMap from './ConceptMap.tsx'

export default function AuthPage() {
  const [isNew, setIsNew] = useState(false)

  return (
    <div className="grid min-h-svh md:grid-cols-2">
      <aside className="flex flex-col justify-between gap-6 bg-ink px-6 py-6 text-white md:p-12">
        <p className="font-semibold">Personal Learning Platform</p>
        <ConceptMap />
        <p className="hidden max-w-sm text-lg text-balance md:block">
          Add your slides, chapters and notes, and see how the ideas in them connect.
        </p>
      </aside>
      <main className="flex items-center px-6 py-12 md:p-12">
        {/* The key gives each form a fresh start, without the other one's errors. */}
        <AuthForm key={String(isNew)} isNew={isNew} onSwitch={() => setIsNew(!isNew)} />
      </main>
    </div>
  )
}

function AuthForm({ isNew, onSwitch }: { isNew: boolean; onSwitch: () => void }) {
  const queryClient = useQueryClient()
  const { mutate, isPending, error } = useMutation({
    mutationFn: (values: NewUser) => (isNew ? createAccount(values) : logIn(values)),
    // Stays pending until the profile has loaded and this page is replaced.
    onSuccess: () => {
      // Someone else may have used this page before, and their session may have ended without logging out.
      queryClient.removeQueries({ predicate: (query) => query.queryKey[0] !== 'me' })
      return queryClient.invalidateQueries({ queryKey: ['me'] })
    },
  })
  const fields = error instanceof ApiError ? error.fields : {}

  function submit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault()
    mutate(Object.fromEntries(new FormData(event.currentTarget)) as unknown as NewUser)
  }

  return (
    <div className="w-full max-w-sm">
      <h1 className="text-3xl font-semibold tracking-tight">{isNew ? 'Create an account' : 'Log in'}</h1>

      <form className="mt-8 grid gap-5" onSubmit={submit}>
        {isNew && (
          <div className="grid gap-5 sm:grid-cols-2">
            <Field label="First name" name="firstName" autoComplete="given-name" maxLength={100} error={fields.firstName} />
            <Field label="Last name" name="lastName" autoComplete="family-name" maxLength={100} error={fields.lastName} />
          </div>
        )}
        <Field label="Email" name="email" type="email" autoComplete="email" maxLength={100} error={fields.email} />
        <Field
          label="Password"
          name="password"
          type="password"
          autoComplete={isNew ? 'new-password' : 'current-password'}
          minLength={isNew ? 8 : undefined}
          hint={isNew ? 'Use at least 8 characters.' : undefined}
          error={fields.password}
        />
        {error && Object.keys(fields).length === 0 && (
          <p role="alert" className="text-danger">
            {error.message}
          </p>
        )}
        <button className="button" disabled={isPending}>
          {isNew ? 'Create account' : 'Log in'}
        </button>
      </form>

      <p className="mt-6 text-ink-soft">
        {isNew ? 'Already have an account? ' : 'New here? '}
        <button type="button" className="link" onClick={onSwitch}>
          {isNew ? 'Log in instead' : 'Create an account'}
        </button>
      </p>
    </div>
  )
}

interface FieldProps extends ComponentProps<'input'> {
  label: string
  name: string
  hint?: string
  error?: string
}

function Field({ label, name, hint, error, ...input }: FieldProps) {
  const note = error ?? hint
  return (
    <div>
      <label htmlFor={name} className="font-medium">
        {label}
      </label>
      <input
        id={name}
        name={name}
        required
        aria-invalid={error ? true : undefined}
        aria-describedby={note && `${name}-note`}
        className="field"
        {...input}
      />
      {note && (
        <p id={`${name}-note`} className={`mt-1.5 text-sm ${error ? 'text-danger' : 'text-ink-soft'}`}>
          {note}
        </p>
      )}
    </div>
  )
}
