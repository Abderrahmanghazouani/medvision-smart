import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { API_BASE_URL } from '../../core/config/api.config';
import { Decision, PageRevues, Revue, StatutRevue, TypeDecision } from './revue.models';

/** Appels à /api/v1/reviews (mask-review-service, via la Gateway). */
@Injectable({ providedIn: 'root' })
export class RevueService {
  private readonly http = inject(HttpClient);
  private readonly url = `${inject(API_BASE_URL)}/reviews`;

  lister(statut: StatutRevue | null, page: number, taille: number): Observable<PageRevues> {
    let params = new HttpParams().set('page', page).set('size', taille);
    if (statut) params = params.set('statut', statut);
    return this.http.get<PageRevues>(this.url, { params });
  }

  lire(id: string): Observable<Revue> {
    return this.http.get<Revue>(`${this.url}/${id}`);
  }

  historique(id: string): Observable<Decision[]> {
    return this.http.get<Decision[]>(`${this.url}/${id}/historique`);
  }

  /**
   * POST multipart /{id}/decision : type, commentaire, verrou (verrou optimiste) et, pour CORRIGER, le masque PNG.
   * Si quelqu'un a décidé entre-temps, le serveur répond 409.
   */
  decider(id: string, type: TypeDecision, verrou: number, commentaire: string | null, masque: File | null): Observable<Decision> {
    const formulaire = new FormData();
    formulaire.append('type', type);
    formulaire.append('verrou', String(verrou));
    if (commentaire) formulaire.append('commentaire', commentaire);
    if (masque) formulaire.append('masqueCorrige', masque, masque.name);
    return this.http.post<Decision>(`${this.url}/${id}/decision`, formulaire);
  }

  masqueValide(id: string): Observable<Blob> {
    return this.http.get(`${this.url}/${id}/masque-valide`, { responseType: 'blob' });
  }
}
