const key = 'campus_bus_trip_session'

export function loadTripSession(userId) {
  try {
    const saved = JSON.parse(sessionStorage.getItem(key))
    if (userId && saved?.userId === userId && Array.isArray(saved.turns) && saved.result?.intent) return saved
  } catch {
    return null
  }
}

export function clearTripSession() {
  try {
    sessionStorage.removeItem(key)
  } catch {
    return false
  }
  return true
}

export function saveTripSession(userId, session) {
  if (!userId || !session.turns.length) return clearTripSession()
  try {
    sessionStorage.setItem(key, JSON.stringify({ ...session, userId }))
  } catch {
    clearTripSession()
  }
}
