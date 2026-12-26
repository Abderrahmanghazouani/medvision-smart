import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { Role, Utilisateur } from '../../core/auth/auth.models';
import { API_BASE_URL } from '../../core/config/api.config';
import { Page } from '../../core/models/page';
import { CreationCompte } from './comptes.models';

/** Appels à /api/v1/users (auth-service, réservé au rôle ADMIN par la Gateway). */
@Injectable({ providedIn: 'root' })
export class ComptesService {
  private readonly http = inject(HttpClient);
  private readonly url = `${inject(API_BASE_URL)}/users`;

  lister(page: number, taille: number): Observable<Page<Utilisateur>> {
    const params = new HttpParams().set('page', page).set('size', taille).set('sort', 'dateCreation,desc');
    return this.http.get<Page<Utilisateur>>(this.url, { params });
  }

  creer(compte: CreationCompte): Observable<Utilisateur> {
    return this.http.post<Utilisateur>(this.url, compte);
  }

  changerStatut(id: string, actif: boolean): Observable<Utilisateur> {
    return this.http.patch<Utilisateur>(`${this.url}/${id}/statut`, { actif });
  }

  changerRoles(id: string, roles: Role[]): Observable<Utilisateur> {
    return this.http.put<Utilisateur>(`${this.url}/${id}/roles`, { roles });
  }
}
