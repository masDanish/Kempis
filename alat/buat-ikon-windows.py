"""Menggambar ikon Windows dari bentuk yang sama dengan ikon Android. Perlu Pillow: python alat/buat-ikon-windows.py"""
import pathlib
from PIL import Image, ImageDraw

TUJUAN = pathlib.Path(__file__).parent.parent / 'windows/runner/resources/app_icon.ico'
B = 4  # digambar lebih besar lalu dikecilkan supaya tepinya halus


def gambar(n):
    s = n * B
    im = Image.new('RGBA', (s, s))
    d = ImageDraw.Draw(im)
    d.rounded_rectangle((0, 0, s - 1, s - 1), s * .22, fill='#171717')
    # Kanvas Android 108, bagian yang terlihat hanya 24 sampai 84. Di ukuran kecil garisnya ditebalkan.
    k = s / 62
    tebal = (6 if n > 32 else 7.5) * k
    p = lambda x, y: ((x - 23) * k, (y - 23) * k)
    for t in ([(42, 30), (54, 41), (66, 30)], [(42, 78), (54, 67), (66, 78)]):
        t = [p(*x) for x in t]
        d.line(t, fill='white', width=round(tebal), joint='curve')
        for x, y in t:
            d.ellipse((x - tebal / 2, y - tebal / 2, x + tebal / 2, y + tebal / 2), fill='white')
    d.rounded_rectangle((*p(30, 49), *p(78, 59)), 5 * k, fill='#FF7A2F')
    return im.resize((n, n), Image.LANCZOS)


ukuran = [256, 128, 64, 48, 40, 32, 24, 20, 16]
semua = [gambar(n) for n in ukuran]
semua[0].save(TUJUAN, sizes=[(n, n) for n in ukuran], append_images=semua[1:])

# Gambar pemasangnya: satu di samping halaman pertama, satu di pojok halaman lain.
samping = Image.new('RGB', (410, 797), '#171717')
i = gambar(200)
samping.paste(i, (105, 298), i)
samping.save(TUJUAN.with_name('pemasang_samping.png'), optimize=True)
gambar(138).save(TUJUAN.with_name('pemasang_pojok.png'), optimize=True)
