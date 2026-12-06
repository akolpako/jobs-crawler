import { Schemas } from './schemas';

/** `GET /api/cv`: the one CV of the user or `null`, and whether the model may give recommendations on it. */
export type CvResponse = Schemas['CvResponse'];
export type Cv = Schemas['CvBody'];
/** Whether a call of the model can start now and, if not, what stops it. */
export type CvAdvice = Schemas['CvAdviceBody'];
/** One check without a model: its key, its severity and the values its sentence is built from. */
export type CvFinding = Schemas['CvFindingBody'];
export type CvFindingKey = Schemas['CvFindingKey'];
export type CvSeverity = Schemas['CvSeverity'];
/** The general recommendations as stored, or the state of the call that makes them. */
export type CvReview = Schemas['CvReviewBody'];
export type CvRecommendation = Schemas['CvRecommendationBody'];
export type AdviceState = Schemas['AdviceState'];
/** The text of the CV in the order the parser got it. */
export type CvText = Schemas['CvTextBody'];
/** `GET /api/vacancies/{id}/cv-fit`: the CV against one vacancy; `cv: false` without a CV. */
export type CvFit = Schemas['CvFitBody'];
export type CvFitCall = Schemas['CvFitAdviceBody'];
export type CvKeyword = Schemas['CvKeywordBody'];
