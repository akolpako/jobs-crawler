import { components } from './generated/openapi';

/** The shapes of `api/openapi.yaml`, generated from the server; the files of this folder name them for the UI. */
export type Schemas = components['schemas'];

/**
 * A type the UI knows narrower than the wire: it compiles only while every value of `Narrow` is a value of `Wire`, so
 * a change of the server's description that the narrowing no longer fits breaks the build.
 */
export type Narrows<Narrow extends Wire, Wire> = Narrow;
