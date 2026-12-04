# Gemini demo without cloud deployment

The debug Android app can call a small Gemini proxy running on the development
computer. It binds only to `127.0.0.1`; the Android Emulator reaches it at
`10.0.2.2:8787`. The API key is entered into the server terminal, is never
written to disk by this helper, and is never placed in the APK. Release builds
continue to use the Firebase Callable Function configuration.

## Run for a course demo

1. Create a Gemini API key in Google AI Studio and check the current free-tier
   quota for `gemini-3.5-flash-lite`.
2. From the project root, start the server:

   ```powershell
   .\tools\run-local-gemini.ps1
   ```

3. Start the Android Emulator and run the **debug** app. From Reader, open the
   assistant and ask about the current chapter. The local server sends the
   chapter's Room-cached content to Gemini; mock catalog content is labeled as
   coursework demo data.
4. Keep the server terminal open while demonstrating. Press Ctrl+C to stop it.

The proxy is intended only for the developer's Emulator. It has no public
authentication and must not be exposed to a LAN or deployed as a production
service. It enforces a small in-process request limit and does not log prompts
or keys. Gemini's free quota and availability can change; requests beyond the
free tier may incur provider charges. No Firebase Functions deployment or
Blaze plan is required for this local demonstration path. The provider's free
tier may use submitted prompts to improve its services, so use the coursework's
demo catalog and never send passwords, account data, or private user content.

## Verify server-side validation

```powershell
python -m unittest discover -s tools -p "test_*.py"
```
