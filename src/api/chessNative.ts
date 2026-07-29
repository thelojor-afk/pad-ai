/**
 * Drop-in replacement for frontend/src/api/chess.js.
 *
 * DESIGN GOAL: identical function names, identical parameter order,
 * identical response shapes (same snake_case keys FastAPI returned) as
 * the original chess.js. That means switching your components over is
 * ONLY an import-path change -- no other code in App.jsx,
 * CornerConfirmStep.jsx, BoardEditorStep.jsx, or AnalysisStep.jsx needs
 * to change at all. Response shapes below were taken directly from
 * backend/main.py's actual return dicts (detect_corners_endpoint,
 * refine_corners_endpoint, classify_endpoint, edit_fen, analyze), not
 * guessed.
 */

import { registerPlugin } from '@capacitor/core';

interface ChessOfflinePlugin {
  detectCorners(options: { imageBase64: string; isPhysical: boolean }): Promise<any>;
  refineCorners(options: { imageBase64: string; corners: number[][]; isPhysical: boolean }): Promise<any>;
  classify(options: { imageBase64: string; grid: number[][][]; isPhysical: boolean }): Promise<any>;
  editFen(options: { squareLabels: Record<string, string>; turn: string }): Promise<any>;
  savePgnToDownloads(options: { fileName: string; content: string }): Promise<any>;
  analyze(options: { fen: string; turn: string; numMoves: number }): Promise<any>;
  analyzeStream(options: { fen: string; turn: string; numMoves: number; unlimited: boolean }, callback: (data: any, err: any) => void): Promise<any>;
  cancelAnalyzeStream(options: { callbackId: string }): Promise<void>;
  health(): Promise<any>;
  debugPreprocessMosaic(options: { imageBase64: string; grid: number[][][] }): Promise<any>;
}

// Must match @CapacitorPlugin(name = "ChessOffline") in ChessOfflinePlugin.kt
const ChessOffline = registerPlugin<ChessOfflinePlugin>('ChessOffline');

/** Reads a File/Blob into a base64 string (no data: prefix), for the native bridge. */
function fileToBase64(file: File | Blob): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => {
      const result = reader.result as string;
      // strip "data:image/jpeg;base64," prefix -- native side expects raw base64
      resolve(result.substring(result.indexOf(',') + 1));
    };
    reader.onerror = reject;
    reader.readAsDataURL(file);
  });
}

/**
 * Mirrors detectCorners(file, isPhysical) from chess.js exactly.
 * Response shape (from main.py's /detect-corners):
 *   success -> false path: { success, needs_reupload?, needs_manual?, message, original_image_b64 }
 *   success -> true path:  { success, is_physical, corners, grid, overlay_image_b64,
 *                            original_image_b64, tier_used, corner_confidence, message }
 */
export async function detectCorners(file: File, isPhysical: boolean) {
  const imageBase64 = await fileToBase64(file);
  try {
    return await ChessOffline.detectCorners({ imageBase64, isPhysical });
  } catch (e: any) {
    // Native plugin rejections don't naturally carry the {success:false,...}
    // shape chess.js callers expect from a *handled* detection failure --
    // only from a genuine thrown error. Surface it as a thrown Error, same
    // as the original post()'s !res.ok branch did, so callers' try/catch
    // still works unchanged.
    throw new Error(e?.message || 'Board detection failed.');
  }
}

/**
 * Mirrors refineCorners(imageB64, corners, isPhysical) from chess.js.
 * corners: [[x,y], [x,y], [x,y], [x,y]] -- same array-of-pairs shape the
 * Python side used (np.array(...).tolist()), not {x,y} objects.
 * Response: { success, corners, grid, overlay_image_b64 }
 */
export async function refineCorners(imageB64: string, corners: number[][], isPhysical: boolean) {
  return ChessOffline.refineCorners({ imageBase64: imageB64, corners, isPhysical });
}

/**
 * Mirrors classify(imageB64, grid, isPhysical) from chess.js.
 * grid: (9,9,2) nested array, exactly as /detect-corners returned it.
 * Response: { success, is_physical, fen, warnings, square_labels,
 *             confidences, low_confidence_squares, corner_detection_confidence? }
 */
export async function classify(imageB64: string, grid: number[][][], isPhysical: boolean) {
  return ChessOffline.classify({ imageBase64: imageB64, grid, isPhysical });
}

/**
 * Mirrors editFen(squareLabels, turn) from chess.js.
 * Response: { success, fen, warnings }
 */
export async function editFen(squareLabels: Record<string, string>, turn: string) {
  return ChessOffline.editFen({ squareLabels, turn });
}

/**
 * Saves text content straight into the device's public Downloads folder
 * via ChessOfflinePlugin.kt's savePgnToDownloads (MediaStore-backed on
 * Android 10+, no permission prompt). This is a genuine download -- unlike
 * @capacitor/share, which only ever surfaces apps that register as a
 * share *receiver* (messaging apps etc.) and was never going to show a
 * "save to my device" option regardless of how it was called.
 * Response: { success, uri }
 */
export async function savePgnToDownloads(fileName: string, content: string) {
  return ChessOffline.savePgnToDownloads({ fileName, content });
}

/**
 * Mirrors analyze(fen, turn, numMoves) from chess.js.
 * Response: { success, eval_cp, eval_type, mate_in, best_moves, score_bar }
 * -- best_moves: [{ uci, san, eval_cp, eval_type, mate_in }, ...]
 */
export async function analyze(fen: string, turn: string, numMoves: number = 3) {
  return ChessOffline.analyze({ fen, turn, numMoves: Math.min(numMoves, 5) });
}

export async function health() {
  return ChessOffline.health();
}

/**
 * DEBUG ONLY: returns a mosaic image (base64 PNG) of all 64 squares exactly
 * as the classifier sees them -- call this from your browser/WebView dev
 * console after a detectCorners call, e.g.:
 *   const res = await window.__chessDebug.mosaic(originalB64, grid)
 *   // then open res.mosaic_image_b64 as a data URL to inspect it
 */
export async function debugPreprocessMosaic(imageB64: string, grid: number[][][]) {
  return ChessOffline.debugPreprocessMosaic({ imageBase64: imageB64, grid });
}

/**
 * Mirrors analyzeStream(fen, turn, numMoves, onUpdate, onError) from
 * chess.js exactly -- same signature, same returned "close" function.
 *
 * chess.js's version opened a WebSocket to /ws/analyze. There's no server
 * to open a socket to here, so this uses Capacitor's callback-style plugin
 * call instead (same mechanism apps like Geolocation.watchPosition use for
 * "one call, many results over time"): passing a callback function as the
 * 2nd argument to a plugin method switches it from "returns one Promise"
 * to "invokes this callback repeatedly." Native side is
 * ChessOfflinePlugin.kt's analyzeStream(), which calls resolve() once per
 * depth update.
 *
 * CAPACITOR VERSION NOTE: the exact call signature/return type for
 * callback-style plugin methods differs slightly across Capacitor major
 * versions (some return the callback ID as a plain string directly, some
 * wrap it in a handle object with .remove()). Written below for the
 * common `await Plugin.method(options, callback)` -> string ID form;
 * check this against whatever @capacitor/core version you land on and
 * adjust `startStream`/the returned close function if it doesn't match.
 */
export function analyzeStream(
  fen: string,
  turn: string,
  numMoves: number = 3,
  onUpdate: (result: any) => void,
  onError?: (e: Error) => void,
  unlimited: boolean = false
): () => void {
  let callbackId: string | null = null;
  let cancelled = false;

  const startStream = async () => {
    try {
      const id = await (ChessOffline as any).analyzeStream(
        { fen, turn, numMoves, unlimited },
        (data: any, err: any) => {
          if (cancelled) return;
          if (err || data?.success === false) {
            onError?.(new Error(err?.message || data?.error || 'Analysis failed'));
            return;
          }
          onUpdate?.(data);
        }
      );
      // See CAPACITOR VERSION NOTE above -- adjust this line if your
      // Capacitor version returns a handle object instead of a raw ID.
      callbackId = typeof id === 'string' ? id : id?.id ?? null;
      if (cancelled && callbackId) {
        ChessOffline.cancelAnalyzeStream({ callbackId });
      }
    } catch (e: any) {
      if (!cancelled) onError?.(new Error(e?.message || 'Analysis connection failed'));
    }
  };

  startStream();

  return () => {
    cancelled = true;
    if (callbackId) {
      ChessOffline.cancelAnalyzeStream({ callbackId });
    }
  };
}