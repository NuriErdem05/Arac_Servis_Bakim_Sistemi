import { expireSession, getSession } from './authSession';

export class ApiError extends Error {
  constructor(message, status = 0, fieldErrors = {}) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.fieldErrors = normalizeFieldErrors(fieldErrors);
  }
}

function normalizeFieldErrors(errors) {
  if (!errors || typeof errors !== 'object') return {};
  if (Array.isArray(errors)) {
    return Object.fromEntries(errors
      .filter((item) => item && (item.field || item.fieldName))
      .map((item) => [item.field || item.fieldName, String(item.message || item.defaultMessage || 'Geçersiz değer.')]));
  }
  return Object.fromEntries(Object.entries(errors).map(([field, message]) => [
    field,
    Array.isArray(message) ? message.join(' ') : String(message ?? 'Geçersiz değer.'),
  ]));
}

export async function apiRequest(path, { method = 'GET', body, signal, authenticated = true } = {}) {
  const token = authenticated ? getSession().token : null;
  try {
    const response = await fetch(`/api${path}`, {
      method,
      signal,
      headers: {
        Accept: 'application/json',
        ...(token ? { Authorization: `Bearer ${token}` } : {}),
        ...(body !== undefined ? { 'Content-Type': 'application/json' } : {}),
      },
      ...(body !== undefined ? { body: JSON.stringify(body) } : {}),
    });

    if (response.status === 401 && token) expireSession(token);

    const text = await response.text();
    let data = null;
    if (text) {
      try {
        data = JSON.parse(text);
      } catch {
        if (response.ok) {
          throw new ApiError('Sunucudan beklenen veri alınamadı. Lütfen tekrar deneyin.', response.status);
        }
      }
    }

    if (!response.ok) {
      const fallback = {
        400: 'Girilen bilgileri kontrol edip tekrar deneyin.',
        401: token ? 'Oturumunuz sona erdi. Devam etmek için tekrar giriş yapın.' : 'E-posta adresinizi ve şifrenizi kontrol edin.',
        403: 'Bu işlem için yetkiniz bulunmuyor.',
        404: 'İstenen kayıt bulunamadı.',
        409: 'Bilgiler değişmiş olabilir. Sayfayı yenileyip tekrar deneyin.',
        429: 'Çok fazla istek gönderildi. Biraz bekleyip tekrar deneyin.',
      };
      const message = response.status >= 500
        ? 'Sunucu işlemi tamamlayamadı. Lütfen daha sonra tekrar deneyin.'
        : (typeof data?.message === 'string' && data.message.trim()) || fallback[response.status]
          || 'İşlem tamamlanamadı. Lütfen tekrar deneyin.';
      throw new ApiError(message, response.status, data?.fieldErrors);
    }

    return data;
  } catch (error) {
    if (error.name === 'AbortError' || error instanceof ApiError) throw error;
    throw new ApiError('Sunucuya ulaşılamadı. Bağlantınızı kontrol edip tekrar deneyin.');
  }
}
