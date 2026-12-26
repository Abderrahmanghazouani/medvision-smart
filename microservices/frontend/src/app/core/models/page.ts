/**
 * Page renvoyée par Spring Data (sérialisation VIA_DTO) :
 * { content: [...], page: { size, number, totalElements, totalPages } }.
 */
export interface Page<T> {
  content: T[];
  page: {
    size: number;
    number: number;        // index de la page, à partir de 0
    totalElements: number;
    totalPages: number;
  };
}
