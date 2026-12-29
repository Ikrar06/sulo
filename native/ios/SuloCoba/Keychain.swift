import CryptoKit
import Foundation
import Security
import Shared

/// Sulo's own drawer in the Keychain: for this device only, never synchronised, readable once the phone was unlocked after it started.
/// What the numbers mean is decided in Kotlin.
final class SuloKeychain: CorePhoneKeychain {
    private let service = (Bundle.main.bundleIdentifier ?? "dev.ikrar.sulo") + ".rahasia"

    private func query(_ name: String? = nil) -> [CFString: Any] {
        var query: [CFString: Any] = [
            kSecClass: kSecClassGenericPassword, kSecAttrService: service, kSecAttrSynchronizable: false,
            kSecUseDataProtectionKeychain: true,
        ]
        query[kSecAttrAccount] = name
        return query
    }

    func read(name: String) -> CoreKeychainAnswer {
        var found: CFTypeRef?
        let asked = query(name).merging([kSecReturnData: true, kSecMatchLimit: kSecMatchLimitOne]) { $1 }
        let status = SecItemCopyMatching(asked as CFDictionary, &found)
        return CoreKeychainAnswer(status: status, data: found as? Data)
    }

    func write(name: String, data: Data) -> Int32 {
        let content: [CFString: Any] = [kSecValueData: data, kSecAttrAccessible: kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly]
        let status = SecItemUpdate(query(name) as CFDictionary, content as CFDictionary)
        guard status == errSecItemNotFound else { return status }
        return SecItemAdd(query(name).merging(content) { $1 } as CFDictionary, nil)
    }

    func delete(name: String) -> Int32 { SecItemDelete(query(name) as CFDictionary) }
    func deleteAll() -> Int32 { SecItemDelete(query() as CFDictionary) }

    func freshKey() -> Data { SymmetricKey(size: .bits256).withUnsafeBytes { Data($0) } }

    func seal(text: Data, key: Data, name: String) -> Data? {
        try? AES.GCM.seal(text, using: SymmetricKey(data: key), authenticating: Data(name.utf8)).combined
    }

    func open(sealed: Data, key: Data, name: String) -> Data? {
        guard let box = try? AES.GCM.SealedBox(combined: sealed) else { return nil }
        return try? AES.GCM.open(box, using: SymmetricKey(data: key), authenticating: Data(name.utf8))
    }
}
