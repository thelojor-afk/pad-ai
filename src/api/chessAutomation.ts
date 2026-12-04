import { registerPlugin } from '@capacitor/core';

interface ChessAutomationPlugin {
  openAccessibilitySettings(): Promise<void>;
  accessibilityStatus(): Promise<{ enabled: boolean }>;
  tapMove(options: { fromX: number; fromY: number; toX: number; toY: number }): Promise<{ success: boolean }>;
}
const ChessAutomation = registerPlugin<ChessAutomationPlugin>('ChessAutomation');

export const openChessAccessibilitySettings = () => ChessAutomation.openAccessibilitySettings();
export const getChessAccessibilityStatus = () => ChessAutomation.accessibilityStatus();
/** Coordinates are screen pixels; call only after explicit user confirmation. */
export const tapChessMove = (fromX: number, fromY: number, toX: number, toY: number) =>
  ChessAutomation.tapMove({ fromX, fromY, toX, toY });
