// Extra key dictionaries carried by this fork.
//
// The upstream resource installer replaces the whole `dictionaries` folder
// (see `resources::install_staging`), so anything added to it by hand is lost
// on the next install. These are compiled into the binary and re-applied after
// every resource install and on startup instead.

use std::fs;
use std::path::Path;

/// Files written into `<pm3_dir>/dictionaries`. Names are prefixed so they
/// never collide with a dictionary shipped by the Proxmark3 client.
const EXTRA_DICTS: [(&str, &str); 5] = [
    (
        "mfc_extra.dic",
        include_str!("../dictionaries/mfc_extra.dic"),
    ),
    (
        "mfulc_extra.dic",
        include_str!("../dictionaries/mfulc_extra.dic"),
    ),
    (
        "mfulaes_extra.dic",
        include_str!("../dictionaries/mfulaes_extra.dic"),
    ),
    (
        "mfp_extra.dic",
        include_str!("../dictionaries/mfp_extra.dic"),
    ),
    (
        "iclass_extra.dic",
        include_str!("../dictionaries/iclass_extra.dic"),
    ),
];

/// Writes the bundled dictionaries into `<pm3_dir>/dictionaries`.
///
/// No-op unless that directory already exists: creating it would leave a
/// half-populated resource tree behind before the client resources are
/// installed. Overwrites its own files so an app update ships new keys.
/// Returns the number of files written.
pub fn install(pm3_dir: &Path) -> usize {
    let target = pm3_dir.join("dictionaries");
    if !target.is_dir() {
        return 0;
    }

    let mut written = 0;
    for (name, body) in EXTRA_DICTS {
        if fs::write(target.join(name), body).is_ok() {
            written += 1;
        }
    }
    written
}
