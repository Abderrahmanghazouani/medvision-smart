import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { API_BASE_URL } from '../../core/config/api.config';
import { CreationExamen, Examen, FiltresExamens, PageExamens } from './examens.models';

/** Appels à /api/v1/exams (exam-image-service, via la Gateway). */
@Injectable({ providedIn: 'root' })
export class ExamensService {
  private readonly http = inject(HttpClient);
  private readonly url = `${inject(API_BASE_URL)}/exams`;

  lister(filtres: FiltresExamens, page: number, taille: number): Observable<PageExamens> {
    let params = new HttpParams().set('page', page).set('size', taille);
    if (filtres.jeuDonnees) params = params.set('jeuDonnees', filtres.jeuDonnees);
    if (filtres.statut) params = params.set('statut', filtres.statut);
    return this.http.get<PageExamens>(this.url, { params });
  }

  lire(id: string): Observable<Examen> {
    return this.http.get<Examen>(`${this.url}/${id}`);
  }

  /**
   * L'image est protégée par le JWT : une balise <img src> ne peut pas envoyer l'en-tête Authorization.
   * On la récupère donc en Blob avec HttpClient (l'intercepteur ajoute le jeton), puis on crée une URL locale.
   */
  image(id: string): Observable<Blob> {
    return this.http.get(`${this.url}/${id}/image`, { responseType: 'blob' });
  }

  /**
   * POST multipart : partie « image » (le fichier) + partie « metadonnees » (JSON).
   * La partie JSON doit avoir le type application/json pour que Spring (@RequestPart) la lise.
   */
  televerser(image: File, metadonnees: CreationExamen): Observable<Examen> {
    const formulaire = new FormData();
    formulaire.append('image', image, image.name);
    formulaire.append('metadonnees', new Blob([JSON.stringify(metadonnees)], { type: 'application/json' }));
    return this.http.post<Examen>(this.url, formulaire);
  }

  supprimer(id: string): Observable<void> {
    return this.http.delete<void>(`${this.url}/${id}`);
  }
}
