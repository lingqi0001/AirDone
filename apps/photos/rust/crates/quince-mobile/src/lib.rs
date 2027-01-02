//! Skykeep's engine for Android, as the Kotlin app sees it.
//!
//! Coarse calls only: each crosses the bridge once and does its work here, in Rust, so the
//! app never drives the engine a step at a time. The engine's own crates stay as they are on
//! desktop; this crate only adapts them to what Android gives (its Keystore, through
//! [`SecretStore`]) and what it can call (UniFFI's generated Kotlin).

use std::sync::OnceLock;

uniffi::setup_scaffolding!();

/// Why a call failed, in words the app can show.
#[derive(Debug, thiserror::Error, uniffi::Error)]
/// (`reason`, not `message`: Kotlin exceptions already have a `message`.)
pub enum EngineError {
    #[error("{reason}")]
    Failed { reason: String },
}

impl From<uniffi::UnexpectedUniFFICallbackError> for EngineError {
    fn from(e: uniffi::UnexpectedUniFFICallbackError) -> Self {
        EngineError::Failed { reason: e.reason }
    }
}

/// The app's secret store: Android's Keystore, kept by the Kotlin side, where the session's
/// keys live as they live in the keyring on desktop.
#[uniffi::export(with_foreign)]
pub trait SecretStore: Send + Sync {
    fn get(&self, service: String, name: String) -> Result<Option<String>, EngineError>;
    fn set(&self, service: String, name: String, value: String) -> Result<(), EngineError>;
    fn delete(&self, service: String, name: String) -> Result<(), EngineError>;
}

/// The Kotlin store, seen by the engine as its platform's secrets.
struct Bridged(std::sync::Arc<dyn SecretStore>);

impl quince_auth::PlatformSecrets for Bridged {
    fn get(&self, service: &str, name: &str) -> Result<Option<String>, String> {
        self.0
            .get(service.into(), name.into())
            .map_err(|e| e.to_string())
    }
    fn set(&self, service: &str, name: &str, value: &str) -> Result<(), String> {
        self.0
            .set(service.into(), name.into(), value.into())
            .map_err(|e| e.to_string())
    }
    fn delete(&self, service: &str, name: &str) -> Result<(), String> {
        self.0
            .delete(service.into(), name.into())
            .map_err(|e| e.to_string())
    }
}

/// One runtime for the life of the process: Android starts and stops activities freely, and
/// the engine's work must not start and stop with them.
fn runtime() -> &'static tokio::runtime::Runtime {
    static RT: OnceLock<tokio::runtime::Runtime> = OnceLock::new();
    RT.get_or_init(|| {
        tokio::runtime::Builder::new_multi_thread()
            .worker_threads(2)
            .thread_name("skykeep-engine")
            .enable_all()
            .build()
            .expect("the engine's runtime")
    })
}

/// The engine's version, the same as the desktop app's.
/// Where the app goes when it opens.
#[derive(uniffi::Enum)]
pub enum Reopened {
    Library,
    Code,
    SignIn,
}

/// Hands the engine Android's secret store. Once per process, before anything signs in.
#[uniffi::export]
pub fn start(secrets: std::sync::Arc<dyn SecretStore>) -> Result<(), EngineError> {
    quince_auth::use_platform_secrets(Box::new(Bridged(secrets)))
        .map_err(|reason| EngineError::Failed { reason })
}

/// What signing in decided.
#[derive(uniffi::Enum)]
pub enum SignIn {
    /// Signed in: Apple already trusted this phone.
    Complete,
    /// Apple wants a six-digit code (see [`Account::code_options`]).
    NeedsCode,
}

/// A phone number Apple will send a code to, already masked by Apple.
#[derive(uniffi::Record)]
pub struct TrustedPhone {
    pub id: u64,
    pub masked_number: String,
}

/// Where Apple is willing to send a code.
#[derive(uniffi::Record)]
pub struct CodeOptions {
    /// Devices Apple pushed the code to; zero means nothing arrives on its own.
    pub trusted_devices: u64,
    pub phones: Vec<TrustedPhone>,
    /// Apple refuses more codes for a while.
    pub too_many_codes_sent: bool,
    /// The account signs in with security keys, which Skykeep cannot answer yet.
    pub security_key: bool,
}

/// An error as the app is given it: the reason shown in notifications and logged by the app is
/// redacted as the engine's own log line is, so Apple's query (the account number, the session's
/// ids) never reaches a notification or the phone's log through it.
fn failed(e: impl std::fmt::Display + std::fmt::Debug) -> EngineError {
    log::error(&log::redact(&format!("{e:?}")));
    EngineError::Failed {
        reason: log::redact(&e.to_string()),
    }
}

mod notes;
mod pass;
mod photos;
mod reminders;
pub use notes::{NAttachment, NDoc, NFolder, NFormat, NItem, NMark, NPart, NSpan, NSync, NUnlock};
pub use pass::{DataAccessNow, DataState, SessionState};
pub use photos::{
    PAlbum, PBackup, PFlag, PIndex, PItem, PLibrary, PLibraryChoice, PSharedAlbum, PSize, PSync,
    PView,
};
pub use reminders::{RCounts, REdit, RItem, RList, RSync, RView};

/// The phone's own log, through Android's `liblog`; nothing elsewhere.
mod log {
    /// A line for the phone's log with every web address cut at its `?`: Apple's addresses carry
    /// the account's number and the session's ids in their query, and the log ends up in bug
    /// reports and on any computer connected over USB. The address itself (which call failed)
    /// stays, as the desktop's diagnostics keep it.
    pub fn redact(text: &str) -> String {
        let mut out = String::with_capacity(text.len());
        let mut rest = text;
        while let Some(at) = rest.find("http") {
            let (before, url) = rest.split_at(at);
            out.push_str(before);
            let end = url
                .find(|c: char| c.is_whitespace() || matches!(c, '"' | '\'' | ')' | ','))
                .unwrap_or(url.len());
            let (address, after) = url.split_at(end);
            match address.find('?') {
                Some(q) => {
                    out.push_str(&address[..q]);
                    out.push_str("?…");
                }
                None => out.push_str(address),
            }
            rest = after;
        }
        out.push_str(rest);
        out
    }

    #[cfg(target_os = "android")]
    pub fn error(text: &str) {
        use std::ffi::{c_char, c_int, CString};
        #[link(name = "log")]
        extern "C" {
            fn __android_log_write(
                priority: c_int,
                tag: *const c_char,
                text: *const c_char,
            ) -> c_int;
        }
        const ERROR: c_int = 6;
        let (Ok(tag), Ok(text)) = (
            CString::new("Skykeep"),
            CString::new(text.replace('\0', " ")),
        ) else {
            return;
        };
        // SAFETY: both are valid, NUL-terminated strings that outlive the call.
        unsafe {
            __android_log_write(ERROR, tag.as_ptr(), text.as_ptr());
        }
    }

    #[cfg(not(target_os = "android"))]
    pub fn error(_text: &str) {}
}

/// One Apple Account, signed in or being signed in: the desktop app's own sign-in (SRP,
/// two-factor, the session sealed in the Keystore through [`start`]), unchanged.
#[derive(uniffi::Object)]
pub struct Account {
    client: std::sync::Mutex<quince_auth::Client>,
    /// The app's private files: the session, and each account's library under `libraries/`.
    dir: std::path::PathBuf,
    /// Interrupt a running Reminders pass without touching the next one.
    reminders_cancel: tokio::sync::Notify,
    /// The open library, and whose it is (reminders.rs).
    library: std::sync::Mutex<
        Option<(
            String,
            std::sync::Arc<quince_sync::library_lock::LibraryLock>,
        )>,
    >,
    /// When Apple was last asked whether new iCloud terms (or a repair) are done (pass.rs).
    icloud_asked: std::sync::Mutex<Option<std::time::Instant>>,
}

impl Account {
    /// The session, even after a call that held it panicked: the panic failed that one call
    /// (UniFFI turns it into an exception), and every later one would otherwise fail too,
    /// `has_session` answering "signed out" until the app was killed.
    pub(crate) fn client(&self) -> std::sync::MutexGuard<'_, quince_auth::Client> {
        self.client
            .lock()
            .unwrap_or_else(std::sync::PoisonError::into_inner)
    }
}

#[uniffi::export]
impl Account {
    /// The account whose state lives in `state_dir` (the app's private files).
    #[uniffi::constructor]
    pub fn new(state_dir: String) -> Result<std::sync::Arc<Self>, EngineError> {
        let client = quince_auth::Client::new(std::path::Path::new(&state_dir)).map_err(failed)?;
        Ok(std::sync::Arc::new(Self {
            client: std::sync::Mutex::new(client),
            dir: std::path::PathBuf::from(state_dir),
            library: std::sync::Mutex::new(None),
            reminders_cancel: tokio::sync::Notify::new(),
            icloud_asked: std::sync::Mutex::new(None),
        }))
    }

    /// Signs in again with the session kept from last time; false when there is none to use.
    /// Whether a session is kept on the phone: answered from the phone alone, so the app can
    /// open the library at once and let [`Account::reopen`] check with Apple behind it.
    pub fn has_session(&self) -> bool {
        self.client().has_stored_session()
    }

    /// Where the app goes, as the desktop decides it: offline with a session kept is the
    /// library; only Apple refusing the session, or nothing kept, is sign-in.
    pub fn reopen(&self) -> Result<Reopened, EngineError> {
        let mut c = self.client();
        Ok(match runtime().block_on(c.reopen()).map_err(failed)? {
            quince_auth::Reopen::Library => Reopened::Library,
            quince_auth::Reopen::Code => Reopened::Code,
            quince_auth::Reopen::SignIn => Reopened::SignIn,
        })
    }

    pub fn resume(&self) -> Result<bool, EngineError> {
        let mut c = self.client();
        runtime().block_on(c.resume()).map_err(failed)
    }

    pub fn sign_in(&self, apple_id: String, password: String) -> Result<SignIn, EngineError> {
        let mut c = self.client();
        match runtime()
            .block_on(c.sign_in(&apple_id, &password))
            .map_err(failed)?
        {
            quince_auth::SignInOutcome::Complete => Ok(SignIn::Complete),
            quince_auth::SignInOutcome::NeedsTwoFactor => Ok(SignIn::NeedsCode),
        }
    }

    pub fn code_options(&self) -> Result<CodeOptions, EngineError> {
        let mut c = self.client();
        let o = runtime().block_on(c.two_factor_options()).map_err(failed)?;
        Ok(CodeOptions {
            trusted_devices: o.trusted_device_count,
            phones: o
                .phones
                .into_iter()
                .map(|p| TrustedPhone {
                    id: p.id,
                    masked_number: p.masked_number,
                })
                .collect(),
            too_many_codes_sent: o.too_many_codes_sent,
            security_key: o.security_key,
        })
    }

    /// The code shown on a trusted device.
    pub fn submit_code(&self, code: String) -> Result<(), EngineError> {
        let mut c = self.client();
        runtime()
            .block_on(c.submit_two_factor(&code))
            .map_err(failed)
    }

    pub fn resend_to_devices(&self) -> Result<(), EngineError> {
        let mut c = self.client();
        runtime().block_on(c.resend_to_devices()).map_err(failed)
    }

    pub fn send_sms(&self, phone_id: u64) -> Result<(), EngineError> {
        let mut c = self.client();
        runtime().block_on(c.send_sms(phone_id)).map_err(failed)
    }

    pub fn submit_sms_code(&self, phone_id: u64, code: String) -> Result<(), EngineError> {
        let mut c = self.client();
        runtime()
            .block_on(c.submit_sms_code(phone_id, &code))
            .map_err(failed)
    }

    /// The Apple Account signed in, as Android's account list names it.
    pub fn apple_id(&self) -> Option<String> {
        let c = self.client();
        c.session().apple_id.clone()
    }

    /// The signed-in account's own tag (from Apple's account number, never the Apple ID typed):
    /// the same for every spelling of the Apple ID, different for every other account. Android's
    /// account for this Apple Account carries it, so a sync never runs for another account's.
    pub fn account_tag(&self) -> Option<String> {
        let c = self.client();
        quince_sync::queue::asked_as(&c.service_params())
    }

    /// Remove this account's local Reminders library.
    /// Called before [`Account::sign_out`] when the person chooses Remove from Phone; the app
    /// clears its caches beside it.
    pub fn forget_account(&self) -> Result<(), EngineError> {
        let session = {
            let c = self.client();
            quince_sync::queue::asked_as(&c.service_params())
        };
        // Closed first, so nothing writes into the folder as it goes. Whose it is comes from the
        // session, or else from the library open (a session already half gone still names its
        // library); with neither, nothing can be said to be removed, and the person is told.
        let open = self
            .library
            .lock()
            .unwrap_or_else(std::sync::PoisonError::into_inner)
            .take()
            .map(|(who, _)| who);
        let account = session.or(open).ok_or_else(|| {
            failed("Couldn't tell which account's copy to remove. Sign in again, then remove it.")
        })?;
        let dir = self.dir.join("libraries").join(account);
        match std::fs::remove_dir_all(&dir) {
            Err(e) if e.kind() != std::io::ErrorKind::NotFound => Err(failed(e)),
            _ => Ok(()),
        }
    }

    /// Signs out here: the session forgotten on this phone, its secrets deleted.
    pub fn sign_out(&self) -> Result<(), EngineError> {
        notes::forget_passwords();
        let mut c = self.client();
        c.sign_out().map_err(failed)
    }
}

#[cfg(test)]
mod log_tests {
    /// Apple's query (the account number, the session's ids) never reaches the phone's log;
    /// the address and the rest of the line do.
    #[test]
    fn a_logged_address_loses_its_query() {
        let line = r#"Network(reqwest::Error { url: "https://p42-ckdatabasews.icloud.com/database/1/x?dsid=12345&clientId=ab", source: dns })"#;
        let out = super::log::redact(line);
        assert!(!out.contains("12345") && !out.contains("clientId"), "{out}");
        assert!(
            out.contains("https://p42-ckdatabasews.icloud.com/database/1/x?…"),
            "{out}"
        );
        assert!(out.ends_with("source: dns })"), "{out}");
        assert_eq!(super::log::redact("no address here"), "no address here");
    }
}
