import { HttpContextToken } from '@angular/common/http';

/** Marks requests whose failures should not produce a global snackbar. */
export const SILENT_ERROR = new HttpContextToken<boolean>(() => false);
