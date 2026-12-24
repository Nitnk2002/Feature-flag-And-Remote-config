export const API_BASE_URL = (
  process.env.NEXT_PUBLIC_API_URL || "http://localhost:8080/api"
).replace(/\/+$/, "");
const BASE_URL = API_BASE_URL;

export const getAuthToken = () => {
  if (typeof window !== "undefined") {
    return localStorage.getItem("auth_token");
  }
  return null;
};

export const setAuthToken = (token: string) => {
  if (typeof window !== "undefined") {
    localStorage.setItem("auth_token", token);
  }
};

export const clearAuthToken = () => {
  if (typeof window !== "undefined") {
    localStorage.removeItem("auth_token");
    localStorage.removeItem("auth_user");
  }
};

export const logoutAndRevoke = async () => {
  try {
    const token = getAuthToken();
    await fetch(`${BASE_URL}/auth/logout`, {
      method: "POST",
      credentials: "include",
      headers: token ? { Authorization: `Bearer ${token}` } : {},
    });
  } catch {
    // Ignore network errors during logout cleanup
  } finally {
    clearAuthToken();
    if (typeof window !== "undefined") {
      window.location.href = "/login";
    }
  }
};

export const getAuthUser = (): any => {
  if (typeof window !== "undefined") {
    const userStr = localStorage.getItem("auth_user");
    return userStr ? JSON.parse(userStr) : null;
  }
  return null;
};

export const setAuthUser = (user: any) => {
  if (typeof window !== "undefined") {
    localStorage.setItem("auth_user", JSON.stringify(user));
  }
};

let refreshPromise: Promise<string | null> | null = null;

async function tryRefreshAccessToken(): Promise<string | null> {
  if (refreshPromise) return refreshPromise;
  refreshPromise = (async () => {
    try {
      const res = await fetch(`${BASE_URL}/auth/refresh`, {
        method: "POST",
        credentials: "include",
        headers: { "Content-Type": "application/json" },
      });
      if (!res.ok) return null;
      const data = await res.json();
      if (data?.token) {
        setAuthToken(data.token);
        setAuthUser(data);
        return data.token as string;
      }
      return null;
    } catch {
      return null;
    } finally {
      refreshPromise = null;
    }
  })();
  return refreshPromise;
}

export const apiFetch = async (endpoint: string, options: RequestInit = {}, isRetry = false): Promise<any> => {
  const token = getAuthToken();

  const headers: Record<string, string> = {
    "Content-Type": "application/json",
    ...(options.headers as Record<string, string> | undefined),
  };

  const isPublicAuthEndpoint =
    endpoint.startsWith("/auth/") && !endpoint.startsWith("/auth/logout");

  if (token && !isPublicAuthEndpoint) {
    headers["Authorization"] = `Bearer ${token}`;
  }

  const response = await fetch(`${BASE_URL}${endpoint}`, {
    ...options,
    credentials: "include",
    headers,
  });

  if (!response.ok) {
    if (response.status === 401 && !isRetry && !endpoint.startsWith("/auth/")) {
      const newToken = await tryRefreshAccessToken();
      if (newToken) {
        return apiFetch(endpoint, options, true);
      }
      clearAuthToken();
      if (typeof window !== "undefined") {
        window.location.href = "/login";
      }
    }
    const errorData = await response.text();
    throw new Error(errorData || "API Error occurred");
  }

  const text = await response.text();
  if (!text) return null;

  const parsed = JSON.parse(text);
  // Unwrap Spring Boot PageResponse<T> envelopes for list consumers
  if (
    parsed &&
    typeof parsed === "object" &&
    !Array.isArray(parsed) &&
    Array.isArray(parsed.content) &&
    typeof parsed.totalElements === "number"
  ) {
    return parsed.content;
  }
  return parsed;
};
