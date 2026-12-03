export const colors = {
  background: "#f5f6f8",
  surface: "#ffffff",
  border: "#dde1e6",
  text: "#1f2933",
  muted: "#6b7280",
  primary: "#2563eb",
  danger: "#dc2626",
  success: "#15803d",
};

export function formatDate(isoDate: string): string {
  return new Date(isoDate).toLocaleString();
}
