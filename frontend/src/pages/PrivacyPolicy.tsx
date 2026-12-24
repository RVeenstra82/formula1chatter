import React from 'react';

const PrivacyPolicy: React.FC = () => {
  return (
    <div className="max-w-4xl mx-auto px-4">
      <div className="card p-6 my-8">
        <h1 className="text-3xl font-bold text-white text-center mb-4">Privacy Policy</h1>
        <p className="text-slate-300 mb-6">Last updated: December 24, 2026</p>

        <h2 className="text-xl font-bold text-white mb-3">1. Introduction</h2>
        <p className="text-slate-300 mb-6">
          Welcome to Formula 1 Chatter. We respect your privacy and are committed to protecting your
          personal data. This privacy policy will inform you about how we look after your personal
          data when you visit our website and tell you about your privacy rights.
        </p>

        <h2 className="text-xl font-bold text-white mb-3">2. Data We Collect</h2>
        <p className="text-slate-300 mb-2">
          When you use our service, we may collect the following types of information:
        </p>
        <ul className="list-disc pl-6 mb-4 text-slate-300 space-y-1">
          <li>Basic account information: name, email address, profile picture</li>
          <li>
            If you register with an email address: a password, stored only as a BCrypt hash. We
            never store, and cannot read, your actual password.
          </li>
          <li>
            If you sign in with Facebook: your Facebook user id, name and profile picture, provided
            by Facebook when you use their login service
          </li>
          <li>
            The moment you agreed to this privacy statement, so we can show that consent was given
          </li>
          <li>
            Temporary one-time links for confirming your email address and resetting your password.
            Only a hash of each link is stored, and they are deleted automatically once they expire.
          </li>
          <li>Usage data: predictions, scores, and participation in games</li>
        </ul>
        <p className="text-slate-300 mb-6">
          We do not use tracking cookies, analytics or advertising, and we do not log your IP
          address for this service.
        </p>

        <h2 className="text-xl font-bold text-white mb-3">3. How We Use Your Data</h2>
        <p className="text-slate-300 mb-2">We use your data to:</p>
        <ul className="list-disc pl-6 mb-4 text-slate-300 space-y-1">
          <li>Provide and maintain our service</li>
          <li>Track your participation and scores in prediction games</li>
          <li>
            Send you the two account emails: confirming your address when you register, and
            resetting your password when you ask for it. We send no other email — no newsletters, no
            promotions.
          </li>
        </ul>
        <p className="text-slate-300 mb-6">
          The legal basis is the performance of the agreement between you and us (GDPR art. 6(1)(b))
          for running your account and the game, and your consent (GDPR art. 6(1)(a)) for creating
          the account in the first place. You can withdraw that consent at any time by deleting your
          account.
        </p>

        <h2 className="text-xl font-bold text-white mb-3">4. Data Sharing</h2>
        <p className="text-slate-300 mb-2">
          We don't sell your data to anyone. Your name, profile picture, predictions and scores are
          visible to other signed-in players on the leaderboard and results pages — that is what the
          game is. Your email address is never shown to other users.
        </p>
        <p className="text-slate-300 mb-6">
          We use three processors to run the service: a hosting provider for the application, a
          database provider for storage, and an email provider to deliver the two account emails
          described above. They process this data on our instructions only.
        </p>

        <h2 className="text-xl font-bold text-white mb-3">5. How Long We Keep It</h2>
        <p className="text-slate-300 mb-6">
          Your account data is kept for as long as your account exists, and is removed when you
          delete it. Confirmation and password-reset links are deleted automatically once they
          expire, at the latest a day afterwards. An account that is registered but never confirmed
          has no usable password and can be removed on request.
        </p>

        <h2 className="text-xl font-bold text-white mb-3">6. Your Rights</h2>
        <p className="text-slate-300 mb-2">
          Depending on your location, you may have rights regarding your personal data, including:
        </p>
        <ul className="list-disc pl-6 mb-6 text-slate-300 space-y-1">
          <li>Access to your data</li>
          <li>Correction of your data</li>
          <li>Deletion of your data</li>
          <li>Restriction of processing</li>
          <li>Data portability</li>
        </ul>

        <h2 className="text-xl font-bold text-white mb-3" id="data-deletion">
          7. Data Deletion Process
        </h2>
        <p className="text-slate-300 mb-4">
          The quickest route is to do it yourself: open your profile page and choose "Delete my
          account". That removes your account and your predictions immediately. If you would rather
          ask us:
        </p>
        <p className="text-slate-300 mb-2">
          You have the right to request deletion of your personal data. To request deletion of your
          account and associated data:
        </p>
        <ol className="list-decimal pl-6 mb-4 text-slate-300 space-y-1">
          <li>
            Send an email to <strong>formula1chatter.lip445@slmails.com</strong> with the subject
            line "Data Deletion Request"
          </li>
          <li>Include your full name and email address associated with your account</li>
          <li>
            We will process your request within 30 days and send a confirmation email when completed
          </li>
        </ol>
        <p className="text-slate-300 mb-4">
          For Facebook users: You can also revoke access to our application through your Facebook
          settings at any time.
        </p>
        <p className="text-slate-300 mb-2">When you delete your account, we will:</p>
        <ul className="list-disc pl-6 mb-6 text-slate-300 space-y-1">
          <li>Delete your account: name, email address, password hash and profile picture</li>
          <li>Delete all predictions you made, including the scores attached to them</li>
          <li>Delete any outstanding confirmation or password-reset links</li>
        </ul>

        <h2 className="text-xl font-bold text-white mb-3">8. Contact</h2>
        <p className="text-slate-300 mb-6">
          If you have any questions about this Privacy Policy or need to exercise your rights
          regarding your data, please contact us at: formula1chatter.lip445@slmails.com
        </p>
      </div>
    </div>
  );
};

export default PrivacyPolicy;
