//! Aturan pemindahan tombol. Bit 0-15 = kode 0x130-0x13f, bit 16-19 = D-pad atas, bawah, kiri, kanan.
pub const LT: u32 = 1 << 8;
pub const RT: u32 = 1 << 9;
pub const ATAS: u32 = 1 << 16;
pub const BAWAH: u32 = 1 << 17;
pub const KIRI: u32 = 1 << 18;
pub const KANAN: u32 = 1 << 19;

#[derive(Clone, Copy, Debug, PartialEq)]
pub struct Aturan { pub dari: u32, pub ke: u32 }

pub fn bit(kode: u16) -> u32 {
    match kode { 0x130..=0x13f => 1 << (kode - 0x130), 0x220..=0x223 => 1 << (16 + kode - 0x220), _ => 0 }
}

/// Contoh: `13d=136,138+139=13c,131=0` (0 = tombol dimatikan).
pub fn baca(teks: &str) -> Option<Vec<Aturan>> {
    let sisi = |t: &str| t.split('+').try_fold(0, |b, k| match bit(u16::from_str_radix(k, 16).ok()?) { 0 => None, n => Some(b | n) });
    teks.split(',').filter(|t| !t.is_empty()).map(|a| { let (d, k) = a.split_once('=')?; Some(Aturan { dari: sisi(d)?, ke: if k == "0" { 0 } else { sisi(k)? } }) }).collect()
}

/// Semua aturan dinilai dari tombol asli, sehingga tukar tombol aman.
pub fn terapkan(aturan: &[Aturan], asli: u32) -> u32 {
    let (mut buang, mut tambah) = (0, 0);
    for a in aturan.iter().filter(|a| asli & a.dari == a.dari) { buang |= a.dari; tambah |= a.ke; }
    (asli & !buang) | tambah
}

/// Pelatuk tetap analog, kecuali diubah oleh sebuah aturan.
pub fn pelatuk(aturan: &[Aturan], bit: u32, asli: u32, hasil: u32, nilai: i32, (min, max): (i32, i32)) -> i32 {
    let dari = aturan.iter().any(|a| a.dari == bit);
    match (hasil & bit != 0, asli & bit != 0) { (true, false) => max, (true, true) if dari => max, (false, true) => min, (false, false) if dari => min, _ => nilai }
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test] fn baca_aturan() { assert_eq!(baca("13d=136,138+139=13c,131=0").unwrap(), [Aturan { dari: 1 << 13, ke: 1 << 6 }, Aturan { dari: LT | RT, ke: 1 << 12 }, Aturan { dari: 2, ke: 0 }]); assert!(baca("13d=999").is_none() && baca("=136").is_none()); assert!(baca("").unwrap().is_empty()); }
    #[test] fn tukar_dan_kombinasi() { let a = baca("130=131,131=130,133+134=13c").unwrap(); assert_eq!((terapkan(&a, 1), terapkan(&a, 2), terapkan(&a, 3)), (2, 1, 3)); assert_eq!((terapkan(&a, 8), terapkan(&a, 24)), (8, 1 << 12)); }
    #[test] fn pelatuk_analog() {
        let b = (0, 255); let a = baca("13d=138").unwrap();
        assert_eq!(pelatuk(&a, LT, 0, 0, 30, b), 30); assert_eq!(pelatuk(&a, LT, LT, LT, 120, b), 120); assert_eq!(pelatuk(&a, LT, 1 << 13, LT, 0, b), 255);
        let a = baca("138=136").unwrap(); assert_eq!(pelatuk(&a, LT, LT, 1 << 6, 200, b), 0); assert_eq!(pelatuk(&a, LT, 0, 0, 30, b), 0);
    }
}
