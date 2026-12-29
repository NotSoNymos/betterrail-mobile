# Mobile

Standalone Android Gradle root. No imports from the web app, Node host or Bun workspace. Device.kt owns Android Keystore and the private profile. Transport.kt consumes br9 invitations, connects over WSS, pins the inner TLS peer, presents the client certificate and exchanges bounded length-prefixed JSON over br-mobile/1. A short-lived loopback socket pair feeds encrypted bytes to the platform TLS stack. No HTTP listener, WebView or agent credentials.

RailModel.kt owns the session cache, RPC correlation, explicit mutations, reconnect and refresh. Reconnection reloads state and never resends writes. MainActivity.kt renders Compose panes, scanner and controls. The app speaks to BetterRail’s deploy/remote/mobile.mjs on an authorized PC via a relay that only forwards encrypted bytes. Changes to protocol or projection require a matching host test and mobile tests.

R9.2 requires security=2, a known role and an explicit allProjects flag. The host enforces authorization. The app drops old unbound keys, checks the relay with the user, uses a five-minute auth-bound Keystore key, and closes the tunnel and clears chat state on stop or a four-minute lock. Android 10 uses the platform credential flow. Later versions support strong biometric or device credential. Test pairing, lock, revocation, expired keys and scanner return on a real device before production use.

R9.2.1 shows the normal composer for developer grants with directPrompts=true. Older hosts and grants display the legacy approval notice. Reconnect never repeats a write.

R9.4.1 permits signing TLS provider digests in Android Keystore. New invitations use a v3 alias even after a failed v2 attempt. Store the key version together with the profile. Reconnecting to an existing profile without a version uses v2. Expose the confirmation code only after inner TLS, ALPN and pin verification and the invitation proof write. Show failure stages and exception types without raw exception messages or invitations.
