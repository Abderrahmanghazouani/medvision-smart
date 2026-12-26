/**
 * Erreur d'API normalisée. Le backend répond au format ProblemDetail (RFC 9457) :
 * { type, title, status, detail, instance, ...propriétés }.
 */
export interface ApiError {
  status: number;                       // 0 = serveur injoignable
  title: string;
  detail: string;
  fieldErrors: Record<string, string>;  // erreurs de validation par champ (400)
  extras: Record<string, unknown>;      // autres propriétés (ex. bloqueJusqua)
}

export function isApiError(value: unknown): value is ApiError {
  return typeof value === 'object' && value !== null && 'status' in value && 'detail' in value;
}
