//! Inti StikRemap Android, dijalankan dengan izin shell (Shizuku atau adb).
//!   daftar | jalan <aturan> <vid:pid> | palsu <detik> [vid] [pid]
//!   lepas <port> <kode> <perintah...> = lepas dari sambungan adb, lalu memakai soket ke aplikasi sebagai stdin dan stdout
//! `jalan` mengambil alih stik asli (EVIOCGRAB), lalu membuat stik virtual dengan tombol yang sudah dipindah.
//! Berhenti saat stdin ditutup. Bila mati dengan cara apa pun, kernel mengembalikan stik asli.
mod peta;
use peta::*;
use std::{fs, io::{self, Read, Write}, os::fd::AsRawFd, os::unix::fs::OpenOptionsExt, time::{Duration, Instant}};

const EV_SYN: u16 = 0; const EV_KEY: u16 = 1; const EV_ABS: u16 = 3; const SYN_DROPPED: u16 = 3;
const HATX: usize = 16; const HATY: usize = 17; const JUMLAH: usize = 18;
const AKHIRAN: &str = " (StikRemap)";

#[repr(C)] #[derive(Clone, Copy, Default)] struct Id { bus: u16, vid: u16, pid: u16, versi: u16 }
#[repr(C)] #[derive(Clone, Copy, Default)] struct Abs { nilai: i32, min: i32, max: i32, fuzz: i32, flat: i32, res: i32 }
#[repr(C)] struct Setup { id: Id, nama: [u8; 80], ff: u32 }
#[repr(C)] struct AbsSetup { kode: u16, abs: Abs }
#[repr(C)] #[derive(Clone, Copy)] struct Event { detik: i64, mikro: i64, jenis: u16, kode: u16, nilai: i32 }

fn ioctl<T>(f: &fs::File, req: u32, arg: *mut T) -> io::Result<i32> {
    let r = unsafe { libc::ioctl(f.as_raw_fd(), req as _, arg) };
    if r < 0 { Err(io::Error::last_os_error()) } else { Ok(r) }
}
fn ioctl_nilai(f: &fs::File, req: u32, v: usize) -> io::Result<i32> { ioctl(f, req, v as *mut u8) }

struct Stik { jalur: String, f: fs::File, nama: String, phys: [u8; 64], uniq: [u8; 64], id: Id, tombol: Vec<u16>, abs: Vec<(u16, Abs)> }

fn bit_nyala(f: &fs::File, req: u32) -> Vec<u16> {
    let mut b = [0u8; 96]; let _ = ioctl(f, 0x8060_4500 | req, b.as_mut_ptr());
    (0..768u16).filter(|i| b[*i as usize / 8] >> (i % 8) & 1 == 1).collect()
}

fn buka(jalur: &str) -> io::Result<Stik> {
    let f = fs::File::open(jalur)?;
    let (mut n, mut phys, mut uniq, mut id) = ([0u8; 80], [0u8; 64], [0u8; 64], Id::default());
    ioctl(&f, 0x8050_4506, n.as_mut_ptr())?; ioctl(&f, 0x8008_4502, &mut id)?;
    let _ = ioctl(&f, 0x8040_4507, phys.as_mut_ptr()); let _ = ioctl(&f, 0x8040_4508, uniq.as_mut_ptr());
    let abs = bit_nyala(&f, 0x23).into_iter().filter(|a| (*a as usize) < JUMLAH).filter_map(|a| { let mut i = Abs::default(); ioctl(&f, 0x8018_4540 + a as u32, &mut i).ok().map(|_| (a, i)) }).collect();
    Ok(Stik { jalur: jalur.into(), nama: String::from_utf8_lossy(&n).trim_end_matches('\0').into(), phys, uniq, id, tombol: bit_nyala(&f, 0x21), abs, f })
}

fn semua() -> Vec<Stik> {
    let mut d: Vec<_> = fs::read_dir("/dev/input").into_iter().flatten().flatten().map(|e| e.path().display().to_string()).filter(|p| p.contains("event")).filter_map(|p| buka(&p).ok())
        .filter(|s| s.tombol.contains(&0x130)).collect();
    d.sort_by(|a, b| a.jalur.cmp(&b.jalur)); d
}
fn daftar() -> Vec<Stik> { semua().into_iter().filter(|s| !s.nama.contains(AKHIRAN)).collect() }

struct Keadaan { tombol: u32, abs: [i32; JUMLAH], batas: [(i32, i32); JUMLAH], lt: Option<usize>, rt: Option<usize> }

impl Keadaan {
    fn baru(s: &Stik) -> Self {
        let ada = |k: u16| s.abs.iter().any(|a| a.0 == k);
        // Android umumnya memakai rem dan gas; stik lain memakai Z dan RZ bila analog kanannya RX dan RY.
        let (lt, rt) = if ada(9) && ada(10) { (Some(10), Some(9)) } else if ada(2) && ada(5) && ada(3) && ada(4) { (Some(2), Some(5)) } else { (None, None) };
        let mut k = Keadaan { tombol: 0, abs: [0; JUMLAH], batas: [(-1, 1); JUMLAH], lt, rt };
        for (i, a) in &s.abs { k.batas[*i as usize] = (a.min, a.max); }
        k.segarkan(s); k
    }
    fn segarkan(&mut self, s: &Stik) {
        self.tombol = bit_nyala(&s.f, 0x18).into_iter().fold(0, |b, k| b | bit(k));
        for (i, _) in &s.abs { let mut a = Abs::default(); if ioctl(&s.f, 0x8018_4540 + *i as u32, &mut a).is_ok() { self.abs[*i as usize] = a.nilai; } }
    }
    fn catat(&mut self, e: &Event) {
        match e.jenis {
            EV_KEY => { let b = bit(e.kode); if e.nilai != 0 { self.tombol |= b } else { self.tombol &= !b } }
            EV_ABS if (e.kode as usize) < JUMLAH => self.abs[e.kode as usize] = e.nilai,
            _ => {}
        }
    }
    fn hasil(&self, aturan: &[Aturan]) -> (u32, [i32; JUMLAH]) {
        let mut asli = self.tombol;
        for (s, b) in [(self.lt, LT), (self.rt, RT)] { if let Some(s) = s { let (min, max) = self.batas[s]; if (self.abs[s] - min) as i64 * 255 > 60 * (max - min) as i64 { asli |= b; } } }
        for (s, kurang, lebih) in [(HATX, KIRI, KANAN), (HATY, ATAS, BAWAH)] { if self.abs[s] < 0 { asli |= kurang } else if self.abs[s] > 0 { asli |= lebih } }
        let (h, mut abs) = (terapkan(aturan, asli), self.abs);
        for (s, b) in [(self.lt, LT), (self.rt, RT)] { if let Some(s) = s { abs[s] = pelatuk(aturan, b, asli, h, self.abs[s], self.batas[s]); } }
        let arah = |kurang, lebih| (h & lebih != 0) as i32 - (h & kurang != 0) as i32;
        (abs[HATX], abs[HATY]) = (arah(KIRI, KANAN), arah(ATAS, BAWAH));
        (h, abs)
    }
}

enum Virtual { Uhid(fs::File, Vec<usize>), Uinput(fs::File, Vec<usize>) }

/// Kode sumbu ke pemakaian HID (halaman, usage). Kernel mengembalikannya ke kode sumbu yang sama.
fn usage(kode: usize) -> Option<(u8, u8)> { match kode { 0..=5 => Some((1, 0x30 + kode as u8)), 9 => Some((2, 0xC4)), 10 => Some((2, 0xC5)), _ => None } }

impl Virtual {
    fn nama(s: &Stik) -> String { format!("{}{AKHIRAN}", s.nama.chars().take(50).collect::<String>()) }

    /// Identitas (bus, vid, pid, versi, phys, uniq) disamakan dengan stik asli,
    /// sehingga Android menggabungkan keduanya menjadi satu stik.
    fn uhid(s: &Stik) -> io::Result<Self> {
        let f = fs::OpenOptions::new().read(true).write(true).custom_flags(libc::O_NONBLOCK).open("/dev/uhid")?;
        let mut l: Vec<u8> = vec![0x05,0x01, 0x09,0x05, 0xA1,0x01,
            0x05,0x09, 0x19,0x01, 0x29,0x10, 0x15,0x00, 0x25,0x01, 0x75,0x01, 0x95,0x10, 0x81,0x02,
            0x05,0x01, 0x09,0x39, 0x15,0x01, 0x25,0x08, 0x35,0x00, 0x46,0x3B,0x01, 0x65,0x14, 0x75,0x04, 0x95,0x01, 0x81,0x42,
            0x65,0x00, 0x45,0x00, 0x75,0x0C, 0x95,0x01, 0x81,0x03, 0x75,0x20];
        let mut sumbu = vec![];
        for (k, a) in &s.abs { if let Some((h, u)) = usage(*k as usize) {
            l.extend([0x05, h, 0x09, u, 0x17]); l.extend(a.min.to_le_bytes()); l.push(0x27); l.extend(a.max.to_le_bytes()); l.extend([0x81, 0x02]);
            sumbu.push(*k as usize);
        } }
        l.push(0xC0);
        let mut p = vec![0u8; 4376]; p[0] = 11;
        let n = Self::nama(s); let n = &n.as_bytes()[..n.len().min(127)]; p[4..4 + n.len()].copy_from_slice(n);
        p[132..195].copy_from_slice(&s.phys[..63]); p[196..259].copy_from_slice(&s.uniq[..63]);
        p[260..262].copy_from_slice(&(l.len() as u16).to_ne_bytes()); p[262..264].copy_from_slice(&s.id.bus.to_ne_bytes());
        for (i, v) in [s.id.vid, s.id.pid, s.id.versi].iter().enumerate() { p[264 + i * 4..268 + i * 4].copy_from_slice(&(*v as u32).to_ne_bytes()); }
        p[280..280 + l.len()].copy_from_slice(&l);
        (&f).write_all(&p)?;
        Ok(Virtual::Uhid(f, sumbu))
    }

    fn uinput(nama: &str, id: Id, tombol: impl Iterator<Item = u16>, abs: &[(u16, Abs)]) -> io::Result<Self> {
        let f = fs::OpenOptions::new().write(true).open("/dev/uinput")?;
        for e in [EV_KEY, EV_ABS] { ioctl_nilai(&f, 0x4004_5564, e as usize)?; }
        for t in tombol { ioctl_nilai(&f, 0x4004_5565, t as usize)?; }
        let hat = Abs { min: -1, max: 1, ..Default::default() };
        let mut abs: Vec<_> = abs.iter().filter(|a| (a.0 as usize) < HATX).copied().collect(); abs.extend([(16, hat), (17, hat)]);
        for (kode, a) in &abs { ioctl_nilai(&f, 0x4004_5567, *kode as usize)?; ioctl(&f, 0x401c_5504, &mut AbsSetup { kode: *kode, abs: *a })?; }
        let mut s = Setup { id, nama: [0; 80], ff: 0 };
        let n = &nama.as_bytes()[..nama.len().min(79)]; s.nama[..n.len()].copy_from_slice(n);
        ioctl(&f, 0x405c_5503, &mut s)?; ioctl_nilai(&f, 0x5501, 0)?;
        Ok(Virtual::Uinput(f, abs.iter().map(|a| a.0 as usize).collect()))
    }

    /// Sebagian driver kernel menolak identitas tiruan (misalnya PlayStation); saat itu dipakai uinput.
    fn baru(s: &Stik) -> io::Result<Self> {
        if let Ok(v) = Self::uhid(s) {
            let mulai = Instant::now();
            while mulai.elapsed() < Duration::from_millis(1500) {
                if semua().iter().any(|v| v.nama.contains(AKHIRAN) && (v.id.vid, v.id.pid) == (s.id.vid, s.id.pid)) { return Ok(v); }
                std::thread::sleep(Duration::from_millis(60));
            }
        }
        Self::uinput(&Self::nama(s), s.id, 0x130..0x140, &s.abs)
    }

    fn kirim(&mut self, (tombol, abs): (u32, [i32; JUMLAH])) -> io::Result<()> {
        match self {
            Virtual::Uhid(f, sumbu) => {
                let hat = match (abs[HATX].signum(), abs[HATY].signum()) { (0, -1) => 1, (1, -1) => 2, (1, 0) => 3, (1, 1) => 4, (0, 1) => 5, (-1, 1) => 6, (-1, 0) => 7, (-1, -1) => 8, _ => 0 };
                let mut l = (tombol as u16).to_le_bytes().to_vec(); l.extend([hat, 0]);
                for k in sumbu { l.extend(abs[*k].to_le_bytes()); }
                let mut p = 12u32.to_ne_bytes().to_vec(); p.extend((l.len() as u16).to_ne_bytes()); p.extend(l);
                f.write_all(&p)?;
                let mut buang = [0u8; 4380]; while matches!(f.read(&mut buang), Ok(n) if n > 0) {}
                Ok(())
            }
            Virtual::Uinput(f, sumbu) => {
                let mut ev: Vec<_> = (0..16).map(|i| (EV_KEY, 0x130 + i, (tombol >> i & 1) as i32)).collect();
                ev.extend(sumbu.iter().map(|k| (EV_ABS, *k as u16, abs[*k]))); ev.push((EV_SYN, 0, 0));
                let isi: Vec<Event> = ev.into_iter().map(|(jenis, kode, nilai)| Event { detik: 0, mikro: 0, jenis, kode, nilai }).collect();
                f.write_all(unsafe { std::slice::from_raw_parts(isi.as_ptr().cast(), size_of_val(&isi[..])) })
            }
        }
    }
}

fn lapor(t: &str) { let _ = writeln!(io::stdout(), "{t}"); let _ = io::stdout().flush(); }

/// Menunggu data di `fd` atau stdin. Mengembalikan (ada data, stdin ditutup).
fn tunggu(fd: i32, ms: i32) -> (bool, bool) {
    let mut p = [libc::pollfd { fd, events: libc::POLLIN, revents: 0 }, libc::pollfd { fd: 0, events: libc::POLLIN, revents: 0 }];
    if unsafe { libc::poll(p.as_mut_ptr(), 2, ms) } <= 0 { return (false, false); }
    let tutup = p[1].revents != 0 && !matches!(io::stdin().read(&mut [0u8; 64]), Ok(n) if n > 0);
    (p[0].revents != 0, tutup)
}

/// Ok(true) = diminta berhenti, Ok(false) = stik terputus.
fn jalan(aturan: &[Aturan], mut s: Stik) -> io::Result<bool> {
    let mulai = Instant::now();
    // Tombol yang masih ditahan saat diambil alih akan dianggap tertekan terus oleh Android.
    while !bit_nyala(&s.f, 0x18).is_empty() && mulai.elapsed() < Duration::from_secs(3) { std::thread::sleep(Duration::from_millis(50)); }
    let mut v = Virtual::baru(&s)?;
    std::thread::sleep(Duration::from_millis(300));
    ioctl_nilai(&s.f, 0x4004_4590, 1)?;
    let mut k = Keadaan::baru(&s);
    let mut lama = k.hasil(aturan); v.kirim(lama)?;
    lapor(&format!("AKTIF {} {}", matches!(v, Virtual::Uhid(..)) as u8, s.nama));
    loop {
        let (ada, tutup) = tunggu(s.f.as_raw_fd(), -1);
        if tutup { return Ok(true); }
        if !ada { continue; }
        let mut b = [0u8; size_of::<Event>() * 64];
        let n = match s.f.read(&mut b) { Ok(0) => return Ok(false), Ok(n) => n, Err(e) if e.raw_os_error() == Some(libc::ENODEV) => return Ok(false), Err(e) => return Err(e) };
        for b in b[..n].chunks_exact(size_of::<Event>()) {
            let e: Event = unsafe { std::ptr::read_unaligned(b.as_ptr().cast()) };
            if e.jenis != EV_SYN { k.catat(&e); continue; }
            if e.kode == SYN_DROPPED { k.segarkan(&s); }
            let h = k.hasil(aturan);
            if h != lama { v.kirim(h)?; lama = h; }
        }
    }
}

fn layani(aturan: &str, sasaran: &str) -> io::Result<()> {
    let aturan = baca(aturan).ok_or(io::Error::other("aturan tidak dikenal"))?;
    let mut menunggu = false;
    loop {
        match daftar().into_iter().find(|s| format!("{:04x}:{:04x}", s.id.vid, s.id.pid) == sasaran) {
            Some(s) => { menunggu = false; if jalan(&aturan, s)? { return Ok(()); } }
            None => { if !menunggu { menunggu = true; lapor("MENUNGGU"); } }
        }
        if tunggu(-1, 700).1 { return Ok(()); }
    }
}

/// Stik tiruan untuk pengujian: L3, R3, D-pad kiri, gas.
fn palsu(batas: Duration, vid: u16, pid: u16) -> io::Result<()> {
    let s = Abs { max: 255, ..Default::default() };
    let abs = [0, 1, 2, 5, 9, 10].map(|k| (k, s));
    let mut v = Virtual::uinput("Uji Stik Tiruan", Id { bus: 3, vid, pid, versi: 1 }, 0x130..0x13f, &abs)?;
    let mut diam = [0; JUMLAH]; for i in [0, 1, 2, 5] { diam[i] = 128; }
    let mulai = Instant::now();
    while mulai.elapsed() < batas {
        for (t, k, n) in [(1 << 13, 0, 128), (1 << 14, 0, 128), (0, HATX, -1), (0, 9, 200), (0, 2, 255)] {
            let mut a = diam; a[k] = n;
            for x in [(t, a), (0, diam)] { v.kirim(x)?; std::thread::sleep(Duration::from_millis(150)); }
        }
    }
    Ok(())
}

/// Proses anak yang masih terikat ke adbd ikut dihentikan saat sambungan atau debugging ditutup.
fn lepas(port: &str, kode: &str) -> io::Result<()> {
    unsafe {
        if libc::fork() != 0 { libc::_exit(0); }
        libc::setsid();
        if libc::fork() != 0 { libc::_exit(0); }
        libc::signal(libc::SIGPIPE, libc::SIG_IGN);
    }
    let _ = fs::write("/sys/fs/cgroup/cgroup.procs", std::process::id().to_string());
    let mut s = std::net::TcpStream::connect(format!("127.0.0.1:{port}"))?;
    s.set_nodelay(true)?; s.write_all(format!("{kode}\n").as_bytes())?;
    for fd in 0..3 { if unsafe { libc::dup2(s.as_raw_fd(), fd) } < 0 { return Err(io::Error::last_os_error()); } }
    Ok(())
}

fn main() {
    let mut a: Vec<String> = std::env::args().collect();
    if a.get(1).is_some_and(|p| p == "lepas") && a.len() > 4 { if lepas(&a[2], &a[3]).is_err() { return; } a.drain(1..4); }
    let teks = |i: usize| a.get(i).map_or("", String::as_str);
    let hex = |i: usize, bawaan| u16::from_str_radix(teks(i), 16).unwrap_or(bawaan);
    let hasil = match teks(1) {
        "jalan" => layani(teks(2), teks(3)),
        "palsu" => palsu(Duration::from_secs(teks(2).parse().unwrap_or(5)), hex(3, 0x1234), hex(4, 0x5678)),
        _ => { for s in daftar() { println!("{} | {} | {:04x}:{:04x}", s.jalur, s.nama, s.id.vid, s.id.pid); } Ok(()) }
    };
    if let Err(e) = hasil { lapor(&format!("GAGAL {e}")); std::process::exit(1); }
}
