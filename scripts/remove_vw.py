import cv2, numpy as np
src = cv2.imread('/mnt/user-data/uploads/6820eb76-image.png')
img = src.copy()
H, W = img.shape[:2]
cx, cy, rx, ry = 819, 500, 41, 47
mask = np.zeros((H, W), np.uint8)
cv2.ellipse(mask, (cx, cy), (rx, ry), 0, 0, 360, 255, -1)
out = img.astype(np.float32)
for y in range(cy - ry - 2, cy + ry + 3):
    xs = np.where(mask[y] > 0)[0]
    if len(xs) == 0: continue
    x0, x1 = xs[0], xs[-1]
    w = x1 - x0 + 1
    for x in range(x0, x1 + 1):
        # A grade continua para a esquerda: copia a mesma linha, deslocada pela largura da área.
        # Perto da borda direita, mistura com a grade logo à direita do emblema (ainda dentro da grade).
        SHIFT = 42                                  # fica sempre dentro da grade
        left = out[y, x - SHIFT]                   # já preenchido quando cai dentro da área
        t = (x - x0) / max(1, w - 1)
        r_src = x1 + 1 + (x - x0) % 6               # poucos pixels à direita, dentro da grade
        right = img[y, r_src].astype(np.float32)
        k = max(0.0, (t - 0.8) / 0.2)              # só nos últimos 20% da largura
        out[y, x] = left * (1 - k) + right * k
res = out.clip(0, 255).astype(np.uint8)
# borda suave para não aparecer o recorte
soft = cv2.GaussianBlur(mask, (0, 0), 2.0).astype(np.float32)[..., None] / 255.0
final = (res.astype(np.float32) * soft + src.astype(np.float32) * (1 - soft)).astype(np.uint8)
cv2.imwrite('work/logo_sem_vw.png', final)
z = final[400:620, 700:950]
cv2.imwrite('work/vw_removed_zoom.png', cv2.resize(z, (750, 660), interpolation=cv2.INTER_LANCZOS4))
