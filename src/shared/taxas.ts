// Minha Vida · taxas do Banco Central (CDI, Selic, IPCA e Boletim Focus).
// Compartilhado entre o servidor (src/bank.js) e o navegador (src/client/api.js).

export interface BcbSgsItem {
  data: string;
  valor: string;
}

export interface BcbFocusItem {
  Data: string;
  DataReferencia: string;
  Mediana: number;
}

export interface BcbFocusResponse {
  value?: BcbFocusItem[];
}

export interface FocusSeries {
  data: string;
  anos: Record<string, number>;
}

export interface RatesData {
  cdi: number;
  cdiEm: string;
  selic: number | null;
  ipca: number | null;
  ipcaEm: string;
  fonte?: string;
  parcial?: boolean;
  velho?: boolean;
  em?: number;
  focus: {
    selic: FocusSeries | null;
    ipca: FocusSeries | null;
  };
}

export const SGS = (serie: number): string =>
  `https://api.bcb.gov.br/dados/serie/bcdata.sgs.${serie}/dados/ultimos/1?formato=json`;

export const FOCUS = (ind: 'Selic' | 'IPCA'): string =>
  `https://olinda.bcb.gov.br/olinda/servico/Expectativas/versao/v1/odata/ExpectativasMercadoAnuais?$top=12&$filter=Indicador%20eq%20'${ind}'%20and%20baseCalculo%20eq%200&$orderby=Data%20desc&$format=json&$select=Data,DataReferencia,Mediana`;

export const brNum = (v: unknown): number => Number(String(v).replace(',', '.'));

export const brDate = (s: unknown): string => {
  const m = String(s).match(/^(\d{2})\/(\d{2})\/(\d{4})$/);
  return m ? `${m[3]}-${m[2]}-${m[1]}` : '';
};

// Só a pesquisa mais recente: { data, anos: { '2027': 13, '2028': 11.25, ... } }
export function focusPath(j: BcbFocusResponse | null | undefined): FocusSeries | null {
  const v = (j && j.value) || [];
  if (!v.length) return null;
  const d = v[0].Data;
  const anos: Record<string, number> = {};
  for (const x of v) {
    if (x.Data === d && Number.isFinite(x.Mediana)) anos[x.DataReferencia] = x.Mediana;
  }
  return { data: d, anos };
}

export function parseBcbToday(
  cdi: readonly BcbSgsItem[],
  selic: readonly BcbSgsItem[],
  ipca: readonly BcbSgsItem[],
): Omit<RatesData, 'focus'> {
  return {
    cdi: brNum(cdi[0].valor),
    cdiEm: brDate(cdi[0].data),
    selic: brNum(selic[0].valor),
    ipca: brNum(ipca[0].valor),
    ipcaEm: brDate(ipca[0].data),
  };
}
