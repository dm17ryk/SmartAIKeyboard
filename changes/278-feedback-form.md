title: Send feedback without a GitHub account: a private form in the app
issue: 278
events: settings_feedback
---
The four feedback rows of Help & feedback and of the first-run step now open a form in the app: a bug, a feature, an idea or a question, with a title, the text and an optional contact. No GitHub account is needed. The message goes privately to the developer, never to the public project.
For a bug, a switch (on by default) adds the build, the phone model and the Android version, and the form shows exactly what they are. Preview shows the whole message as it will be sent; Send sends it and says thank you. Without a connection, or past the daily limit, the message is kept on the phone, sent later by itself, and listed on the form with Delete; one that still cannot go after 30 days is deleted, and the form says so. Open on GitHub stays as the other way. The keyboard never learns from the form's fields, and Debug mode does not log them.

Test:
- Help & feedback: tap each of the four rows; the form opens with that kind chosen. Back returns to Help & feedback.
- Write a bug with the switch on, tap Preview: check that the build, the model and the Android version shown match the phone; turn the switch off and check that they are gone from the preview. Send it, and check the thank-you.
- Turn on airplane mode and send a question: the form says it is kept; open the form again with the network back, or restart the app, and check that it goes and leaves the waiting list.
- Send six messages in one day: the sixth is kept, and the form says when it will go.
- With a message waiting, check that the form shows how many days it has left and says that messages not sent within 30 days are deleted.
- Open the first-run step from Help & feedback, tap a feedback row, then Back: the step comes back.
- Type in the form with Debug mode on, then check the debug log: no text and no keys from the form. Check that none of the form's words show up as suggestions later.
- Try the form in Russian and in Hebrew (the phone's language), in dark mode and with the phone on its side.
- Open on GitHub on the form opens the matching GitHub page.

Watch for:
- A message that disappears without the thank-you or a "kept" note.
- A waiting message sent twice.
- Form text in the debug log, or form words learned by the keyboard.
- A build without the crash relay that shows the form instead of the GitHub rows.
