package org.example.sriptor.services;

/** Compatibility facade for code that prefers the SessionManager name. */
public final class SessionManager {
    private static final SessionManager INSTANCE = new SessionManager();

    private SessionManager() {}

    public static SessionManager getInstance() { return INSTANCE; }
    public AuthSession session() { return AuthSession.getInstance(); }
    public boolean isAuthenticated() { return session().isAuthenticated(); }
    public boolean isTokenExpired() { return session().isTokenExpired(); }
    public String getAuthorizationHeader() { return session().getAuthorizationHeader(); }
    public void clearSession() { session().clearSession(); }
}

