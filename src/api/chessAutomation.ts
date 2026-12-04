import { registerPlugin } from '@capacitor/core';

interface ChessAutomationPlugin {
  openAccessibilitySettings(): Promise<void>;
  accessibilityStatus(): Promise<{ enabled: boolean }>;
  setSuggestedMove(options: { uci: string }): Promise<{ saved: boolean; uci: string }>;
  tapMove(options: { fromX: number; fromY: number; toX: number; toY: number }): Promise<{ success: boolean }>;
}
const ChessAutomation = registerPlugin<ChessAutomationPlugin>('ChessAutomation');

export const openChessAccessibilitySettings = () => ChessAutomation.openAccessibilitySettings();
export const getChessAccessibilityStatus = () => ChessAutomation.accessibilityStatus();
export const setChessSuggestedMove = (uci: string) => ChessAutomation.setSuggestedMove({ uci });
/** Coordinates are absolute screen pixels; only call after explicit confirmation. */
export const tapChessMove = (fromX: number, fromY: number, toX: number, toY: number) =>
  ChessAutomation.tapMove({ fromX, fromY, toX, toY });
