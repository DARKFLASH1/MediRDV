/** Statuts du cycle de vie d'un rendez-vous (RG-04). */
export type StatutRendezVous = 'RESERVE' | 'CONFIRME' | 'ARRIVE' | 'TERMINE' | 'ANNULE' | 'ABSENT';

/** Libellé français d'un statut, affiché avec le badge. */
export function libelleStatut(statut: StatutRendezVous): string {
  switch (statut) {
    case 'RESERVE':
      return 'Réservé';
    case 'CONFIRME':
      return 'Confirmé';
    case 'ARRIVE':
      return 'Arrivé';
    case 'TERMINE':
      return 'Terminé';
    case 'ANNULE':
      return 'Annulé';
    case 'ABSENT':
      return 'Absent';
  }
}

/** Classe CSS du badge, une par statut. */
export function classeStatut(statut: StatutRendezVous): string {
  return `statut-${statut.toLowerCase()}`;
}
