import { useState, useRef, useCallback } from 'react'
import ReactCrop, { centerCrop, makeAspectCrop } from 'react-image-crop'
import 'react-image-crop/dist/ReactCrop.css'
import { Check, X, RotateCcw } from 'lucide-react'

/**
 * Crop UI shown right after a photo is taken/selected, before it ever
 * reaches board detection. Uses react-image-crop specifically because it
 * gives a real draggable crop rectangle (drag the corners/edges to resize
 * the crop bounds directly) -- NOT react-easy-crop's pan-and-zoom-within-
 * a-fixed-frame style, which doesn't let the crop boundary itself move
 * and was the wrong fit for "let the user adjust how much to crop."
 *
 * Two real benefits, not just UX polish:
 *   1. Standard modern-camera-app expectation (adjust before you commit).
 *   2. Cropping out keyboard/browser-chrome/desk clutter BEFORE detection
 *      runs directly reduces spurious edges feeding Tier 1's Hough-line
 *      search -- less visual noise outside the board = a cleaner, smaller
 *      problem for the CV pipeline, on top of the UX benefit.
 *
 * imageUrl: any src a plain <img> accepts (blob:, data:, file://, http(s)://)
 * onConfirm(blob): called with a cropped image Blob (JPEG)
 * onCancel(): called if the user backs out without cropping
 */
export default function CropStep({ imageUrl, onConfirm, onCancel }) {
  const [crop, setCrop] = useState()
  const [completedCrop, setCompletedCrop] = useState(null)
  const [processing, setProcessing] = useState(false)
  const imgRef = useRef(null)

  // Starts with a generous inset (90% of the image, centered) rather than
  // the full frame, so there's an immediately visible, draggable boundary
  // the moment the image loads -- not just an edge-to-edge crop that looks
  // like nothing is selected yet.
  const onImageLoad = useCallback((e) => {
    const { width, height } = e.currentTarget
    const initial = centerCrop(
      makeAspectCrop({ unit: '%', width: 90 }, width / height, width, height),
      width,
      height
    )
    setCrop(initial)
  }, [])

  const handleReset = useCallback(() => {
    if (!imgRef.current) return
    const { width, height } = imgRef.current
    setCrop(centerCrop(
      makeAspectCrop({ unit: '%', width: 90 }, width / height, width, height),
      width,
      height
    ))
  }, [])

  const handleConfirm = useCallback(async () => {
    if (!completedCrop || !imgRef.current) return
    setProcessing(true)
    try {
      const blob = await getCroppedBlob(imgRef.current, completedCrop)
      onConfirm(blob)
    } catch (e) {
      console.error('Crop failed:', e)
      setProcessing(false)
    }
  }, [completedCrop, onConfirm])

  return (
    <div className="fixed inset-0 z-50 flex flex-col" style={{ background: '#0A0A0A' }}>
      {/* Crop canvas -- fills all available space above the control bar.
          Drag any corner or edge of the highlighted rectangle to resize
          the crop bounds directly; drag inside it to reposition. */}
      <div className="relative flex-1 min-h-0 flex items-center justify-center overflow-auto p-2">
        <ReactCrop
          crop={crop}
          onChange={(_, percentCrop) => setCrop(percentCrop)}
          onComplete={(c) => setCompletedCrop(c)}
          keepSelection
        >
          <img
            ref={imgRef}
            src={imageUrl}
            onLoad={onImageLoad}
            alt="Crop preview"
            style={{ maxHeight: '100%', maxWidth: '100%', display: 'block' }}
          />
        </ReactCrop>
      </div>

      {/* Control bar */}
      <div className="flex-shrink-0 px-4 py-4 flex flex-col gap-3" style={{ background: '#141414', borderTop: '1px solid #262626' }}>
        <p className="text-xs text-center" style={{ color: '#8A8A8A' }}>
          Drag the corners or edges to adjust
        </p>

        <div className="flex items-center gap-2">
          <button
            onClick={onCancel}
            disabled={processing}
            className="flex-1 flex items-center justify-center gap-1.5 py-3 rounded-xl
                       border border-[#333] text-[#8A8A8A] disabled:opacity-50"
          >
            <X size={16} />
            Retake
          </button>
          <button
            onClick={handleReset}
            disabled={processing}
            title="Reset crop"
            className="flex items-center justify-center gap-1.5 py-3 px-4 rounded-xl
                       border border-[#333] text-[#8A8A8A] disabled:opacity-50"
          >
            <RotateCcw size={16} />
          </button>
          <button
            onClick={handleConfirm}
            disabled={processing || !completedCrop?.width}
            className="flex-[2] flex items-center justify-center gap-2 py-3 rounded-xl
                       font-medium disabled:opacity-50"
            style={{ background: '#6B9E6B', color: 'white' }}
          >
            {processing ? (
              <div className="w-4 h-4 border-2 border-white border-t-transparent rounded-full animate-spin" />
            ) : (
              <><Check size={16} /> Use Photo</>
            )}
          </button>
        </div>
      </div>
    </div>
  )
}

/**
 * Extracts exactly the cropped pixel region into a new JPEG Blob.
 * `crop` here is in DISPLAYED-image pixel coordinates (react-image-crop's
 * onComplete callback), so it's scaled up to the image's natural
 * resolution before drawing -- otherwise the crop would be correct on
 * screen but wrong (too small / offset) on the actual full-resolution photo.
 */
async function getCroppedBlob(imgEl, crop) {
  const scaleX = imgEl.naturalWidth / imgEl.width
  const scaleY = imgEl.naturalHeight / imgEl.height

  const canvas = document.createElement('canvas')
  canvas.width = Math.round(crop.width * scaleX)
  canvas.height = Math.round(crop.height * scaleY)
  const ctx = canvas.getContext('2d')

  ctx.drawImage(
    imgEl,
    crop.x * scaleX, crop.y * scaleY, crop.width * scaleX, crop.height * scaleY,
    0, 0, canvas.width, canvas.height
  )

  return new Promise((resolve, reject) => {
    canvas.toBlob(
      (blob) => (blob ? resolve(blob) : reject(new Error('Canvas toBlob failed'))),
      'image/jpeg',
      0.92
    )
  })
}