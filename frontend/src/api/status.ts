export type ServiceState = 'UP' | 'DOWN'

export interface Status {
  backend: ServiceState
  database: ServiceState
}

export async function fetchStatus(): Promise<Status> {
  const response = await fetch('/api/status')
  if (!response.ok) {
    throw new Error(`Status request failed with HTTP ${response.status}`)
  }
  return response.json()
}
