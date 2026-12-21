import { ApiError, request } from './client.ts'

export interface User {
  id: string
  email: string
  firstName: string
  lastName: string
}

export interface Credentials {
  email: string
  password: string
}

export interface NewUser extends Credentials {
  firstName: string
  lastName: string
}

/** The signed-in user, or null when nobody is signed in. */
export async function fetchCurrentUser(): Promise<User | null> {
  try {
    const response = await request('GET', '/api/users/me')
    return await response.json()
  } catch (error) {
    if (error instanceof ApiError && error.status === 401) return null
    throw error
  }
}

export async function logIn({ email, password }: Credentials) {
  try {
    await request('POST', '/api/auth/login', new URLSearchParams({ email, password }))
  } catch (error) {
    if (error instanceof ApiError && error.status === 401) {
      throw new ApiError(401, 'Email or password is incorrect.')
    }
    throw error
  }
}

export async function createAccount(user: NewUser) {
  await request('POST', '/api/users', user)
  await logIn(user)
}

export async function logOut() {
  await request('POST', '/api/auth/logout')
}
