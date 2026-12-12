import type { Rgb } from "./glass-measure.test-helper";

/** Mean color of each product's tile in the design's own render (Lib-Brand 11, 320 px, opaque pixels). */
export const DESIGN_MEAN: Record<string, Rgb> = {
  agora: [165, 169, 177],
  "cibus-iter": [180, 129, 121],
  oleum: [160, 169, 135],
  oeconomicis: [194, 181, 127],
  adiutor: [184, 107, 88],
  fabula: [179, 147, 184],
  aura: [117, 174, 175],
  theatrum: [183, 177, 143],
  curriculum: [197, 166, 135],
  sonus: [196, 143, 115],
  officium: [145, 152, 182],
  tributa: [117, 142, 166],
  quaestio: [188, 152, 175],
  societas: [118, 183, 176],
  creatio: [206, 164, 114],
  album: [200, 172, 157],
};
