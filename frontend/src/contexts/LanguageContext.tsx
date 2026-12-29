import { createContext, useContext, useState, useEffect, useMemo, useCallback } from 'react';
import type { ReactNode } from 'react';

export type Language = 'en' | 'nl';

interface LanguageContextType {
  language: Language;
  setLanguage: (lang: Language) => void;
  t: (key: string) => string;
}

const LanguageContext = createContext<LanguageContextType | undefined>(undefined);

// Translation dictionaries
const translations: Record<Language, Record<string, string>> = {
  en: {
    // Navigation
    'nav.home': 'Home',
    'nav.races': 'Races',
    'nav.leaderboard': 'Leaderboard',
    'nav.logout': 'Logout',
    'nav.stats': 'Statistics',

    // Home page
    'home.title': 'Chatter Championship',
    'home.subtitle': 'Predict race results and compete with friends!',
    'home.loginToStart': 'Login with Facebook to Start Predicting',
    'home.howItWorks': 'How It Works',
    'home.noUpcomingRaces': 'No upcoming races found.',
    'home.step1': 'Login with your Facebook account to start participating',
    'home.step2': 'Make predictions for upcoming races before they start',
    'home.step3': 'Earn points based on the accuracy of your predictions',
    'home.step4': 'Compete with friends and track your standings all season',

    // Races
    'races.upcomingRaces': 'Upcoming Races',
    'races.nextRace': 'Next Race',
    'races.completed': 'Completed',
    'races.inProgress': 'In Progress',
    'races.upcoming': 'Upcoming',
    'races.date': 'Date',
    'races.time': 'Time',
    'races.round': 'Round',
    'races.makePredict': 'Make Prediction',
    'races.viewResults': 'View Results',
    'races.viewRace': 'View Race',
    'races.details': 'Details',
    'races.viewAllRaces': 'View All Races',
    'races.notFound': "The race you're looking for doesn't exist.",
    'races.season': 'Season',
    'races.title': 'F1 Races',
    'races.calendar': 'F1 Race Calendar',
    'races.pastRaces': 'Past Races',
    'races.noRacesFound': 'No Races Found',
    'races.errorLoading': 'There was an error loading the race calendar.',
    'races.noUpcomingScheduled': 'No upcoming races scheduled.',
    'races.noPastRaces': 'No past races found.',
    'races.localTime': 'Local time',
    'races.timeRemaining': 'Time remaining to predict',
    'races.saveBeforeStart': "Don't forget to save your prediction before the race starts!",
    'races.sprintWeekend': 'Sprint Weekend',
    'races.sprint': 'Sprint',
    'races.sprintQualifying': 'Sprint Qualifying',
    'races.friday': 'Friday',
    'races.saturday': 'Saturday',
    'races.sunday': 'Sunday',
    'races.race': 'Race',

    // Race detail
    'race.raceInfo': 'Race Information',
    'race.circuitInfo': 'Circuit Information',
    'race.raceSchedule': 'Race Schedule',
    'race.weekendSchedule': 'Weekend Schedule',
    'race.practiceSessions': 'Practice Sessions',
    'race.practice1': 'Practice 1',
    'race.practice2': 'Practice 2',
    'race.practice3': 'Practice 3',
    'race.qualifying': 'Qualifying',
    'race.scheduleTBA': 'Schedule TBA',
    'race.firstPlace': 'First Place',
    'race.secondPlace': 'Second Place',
    'race.thirdPlace': 'Third Place',
    'race.fastestLap': 'Fastest Lap',
    'race.driverOfDay': 'Driver of the Day',
    'race.results': 'Race Results',

    // Predictions
    'predict.title': 'Make Prediction',
    'predict.back': '← Back',
    'predict.yourPrediction': 'Your Prediction',
    'predict.makeFor': 'Make your prediction for the',
    'predict.raceComplete': 'This race has been completed. You can no longer make predictions.',
    'predict.raceStarted': 'This race has already started. You can no longer make predictions.',
    'predict.firstPlace': 'First Place (5 points)',
    'predict.firstPlaceShort': '1st Place',
    'predict.secondPlace': 'Second Place (3 points)',
    'predict.secondPlaceShort': '2nd Place',
    'predict.thirdPlace': 'Third Place (1 point)',
    'predict.thirdPlaceShort': '3rd Place',
    'predict.fastestLap': 'Fastest Lap (1 point)',
    'predict.driverOfDay': 'Driver of the Day (1 point)',
    'predict.submit': 'Submit Prediction',
    'predict.howScoring': 'How Scoring Works',
    'predict.loginRequired': 'Login Required',
    'predict.needLogin': 'You need to be logged in to make predictions.',
    'predict.loginFacebook': 'Login with Facebook',
    'predict.isComplete': 'is Complete',
    'predict.isInProgress': 'is In Progress',
    'predict.for1stPlace': 'for correctly predicting 1st place',
    'predict.for2ndPlace': 'for correctly predicting 2nd place',
    'predict.for3rdPlace': 'for correctly predicting 3rd place',
    'predict.forFastestLap': 'for correctly predicting fastest lap',
    'predict.forDriverOfDay': 'for correctly predicting driver of the day',
    'predict.canUpdateBeforeStart':
      'You can update your prediction until 5 minutes before the race starts',
    'predict.noMorePredictions': 'It is no longer possible to submit or modify predictions!',
    'predict.saveError': 'An error occurred while saving your prediction. Please try again.',
    'predict.alreadySelected': 'Already selected for',
    'predict.makePredictionFor': 'Make your prediction for',
    'predict.sprintWeekendInfo':
      'This race weekend includes a sprint race on Saturday and the main race on Sunday.',
    'predict.sprintPrediction': 'Sprint Prediction',
    'predict.sprintPredictionInfo': 'Make your prediction for the sprint race (top 3 only)',
    'predict.submitSprintPrediction': 'Submit Sprint Prediction',
    'predict.racePrediction': 'Race Prediction',

    // Prediction teaser
    'predict.teaserTitle': 'Make Your Prediction',
    'predict.teaserDescription': 'Predict race winners, podium finishes, and special awards',
    'predict.teaserFeature1': 'Predict podium finishes (1st, 2nd, 3rd)',
    'predict.teaserFeature2': 'Choose fastest lap and Driver of the Day',
    'predict.teaserFeature3': 'Earn up to 11 points per race',

    // Prediction form
    'prediction.title': 'Make Your Prediction',
    'prediction.subtitle': 'Predict the race outcome and earn points!',
    'prediction.firstPlace': '1st Place',
    'prediction.secondPlace': '2nd Place',
    'prediction.thirdPlace': '3rd Place',
    'prediction.fastestLap': 'Fastest Lap',
    'prediction.driverOfDay': 'Driver of the Day',
    'prediction.selectDriver': 'Select a driver',
    'prediction.savePrediction': 'Save Prediction',
    'prediction.predictionSaved': 'Prediction saved successfully!',
    'prediction.errorSaving': 'Error saving prediction. Please try again.',
    'prediction.alreadyPredicted': 'You have already made a prediction for this race.',
    'prediction.raceCompleted': 'This race has already been completed.',
    'prediction.raceStarted': 'This race has already started.',
    'prediction.timeRemaining': 'Time remaining to predict',
    'prediction.selectAll': 'Please select all predictions before saving.',
    'prediction.yourPrediction': 'Your Prediction',
    'prediction.noPredictionYet': 'No Prediction Yet',
    'prediction.noPredictionCta':
      "You haven't made a prediction for this race yet. Don't miss out!",
    'prediction.noPredictionMade': 'You did not make a prediction for this race.',
    'prediction.editPrediction': 'Edit Prediction',

    // Results
    'results.title': 'Prediction Results',
    'results.notAvailable': 'Results Not Available',
    'results.predictionPodium': 'Prediction Podium',
    'results.notCompleted': 'This race has not been completed yet.',
    'results.userScore': 'Your Score',
    'results.leaderboard': 'Leaderboard',
    'results.noPredictionsMade': 'No predictions were made for this race.',
    'results.allResults': 'All Results',
    'results.rank': 'Rank',
    'results.user': 'User',
    'results.score': 'Score',
    'results.pts': 'pts',

    // Results page
    'results.subtitle': 'See how your predictions performed!',
    'results.yourScore': 'Your Score',
    'results.totalScore': 'Total Score',
    'results.correctPredictions': 'Correct Predictions',
    'results.incorrectPredictions': 'Incorrect Predictions',
    'results.noResults': 'Results not available yet.',
    'results.loading': 'Loading results...',

    // Leaderboard
    'leaderboard.title': 'Season Leaderboard',
    'leaderboard.season': 'Season',
    'leaderboard.yourPosition': 'Your position',
    'leaderboard.of': 'of',
    'leaderboard.noResults': 'No results available for this season yet.',
    'leaderboard.checkBack': 'Check back after races have been completed!',
    'leaderboard.position': 'Position',
    'leaderboard.user': 'User',
    'leaderboard.points': 'Points',
    'leaderboard.you': 'You',
    'leaderboard.viewMode': 'View Mode',
    'leaderboard.seasonTotal': 'Season Total',
    'leaderboard.raceResults': 'Race Results',
    'leaderboard.progress': 'Progress',
    'leaderboard.progressTitle': 'Championship over the season',
    'leaderboard.progressSubtitle': 'Points after every completed race.',
    'leaderboard.progressYou': 'You',
    'leaderboard.progressOthers': 'Other players',
    'leaderboard.progressTable': 'Show the figures as a table',
    'leaderboard.progressErrorTitle': 'The graph could not be loaded',
    'leaderboard.progressErrorDescription':
      'Something went wrong fetching the season standings. Try again in a moment.',
    'leaderboard.selectRace': 'Select Race',
    'leaderboard.noCompletedRaces': 'No completed races available.',
    'leaderboard.raceNotCompleted': 'This race has not been completed yet.',
    'leaderboard.loginToView': 'You need to be logged in to view the leaderboard.',
    'leaderboard.change': 'Change',
    // Champion hero (top three)
    'leaderboard.championLeader': 'Championship leader',
    'leaderboard.raceWinner': 'Race winner',
    'leaderboard.pointsThisSeason': 'points this season',
    'leaderboard.pointsThisRace': 'points this race',
    'leaderboard.second': 'Second',
    'leaderboard.third': 'Third',
    'leaderboard.aheadOfSecond': '+{points} on P2',
    'leaderboard.averagePerRace': 'Avg. {points} per race',
    'leaderboard.racesCounted': '{count} races',
    'leaderboard.raceCounted': '{count} race',
    'leaderboard.participants': '{count} players',
    // Leaderboard page
    'leaderboard.subtitle': 'Track your performance against other users',
    'leaderboard.score': 'Score',
    'leaderboard.noData': 'No leaderboard data available.',
    'leaderboard.race': 'Race',
    'leaderboard.overall': 'Overall',
    'leaderboard.loading': 'Loading leaderboard...',
    'leaderboard.error': 'Error loading leaderboard data.',

    // Statistics
    'stats.title': 'F1 Chatter Statistics',
    'stats.titleSuffix': 'Chatter Statistics',
    'stats.subtitle': 'Explore detailed analytics and insights about predictions and performance',
    'stats.overview': 'Overview',
    'stats.driverPerformance': 'Driver Performance',
    'stats.predictionAccuracy': 'Prediction Accuracy',
    'stats.circuitDifficulty': 'Circuit Difficulty',
    'stats.userComparison': 'User Comparison',
    'stats.seasonProgress': 'Season Progress',
    'stats.constructorPerformance': 'Constructor Performance',
    'stats.totalUsers': 'Total Users',
    'stats.completedRaces': 'Completed Races',
    'stats.totalPredictions': 'Total Predictions',
    'stats.averageScore': 'Average Score',
    'stats.mostPredictedDriver': 'Most Predicted Driver',
    'stats.driverCode': 'Driver Code',
    'stats.noDataAvailable': 'No Data Available',
    'stats.startPredicting': 'Start making predictions to see statistics here!',
    'stats.driverSuccessRates': 'Driver Success Rates',
    'stats.podiumFinishes': 'Podium Finishes',
    'stats.totalPredictionsPerDriver': 'Total Predictions per Driver',
    'stats.predictionAccuracyByType': 'Prediction Accuracy by Type',
    'stats.accuracyRadarChart': 'Accuracy Radar Chart',
    'stats.circuitDifficultyLowerAccuracy':
      'Circuit Difficulty (Lower Accuracy = Higher Difficulty)',
    'stats.circuitAccuracy': 'Circuit Accuracy',
    'stats.predictionsPerCircuit': 'Predictions per Circuit',
    'stats.userTotalScores': 'User Total Scores',
    'stats.userAccuracy': 'User Accuracy',
    'stats.averageScorePerUser': 'Average Score per User',
    'stats.seasonProgressAccuracy': 'Season Progress - Accuracy Over Time',
    'stats.averageScoreProgression': 'Average Score Progression',
    'stats.constructorSuccessRates': 'Constructor Success Rates',
    'stats.correctPredictionsByConstructor': 'Correct Predictions by Constructor',
    'stats.totalPredictionsByConstructor': 'Total Predictions by Constructor',
    'stats.loadingOverview': 'Loading overview...',
    'stats.loadingDriverStatistics': 'Loading driver statistics...',
    'stats.loadingAccuracyData': 'Loading accuracy data...',
    'stats.loadingCircuitData': 'Loading circuit data...',
    'stats.loadingUserData': 'Loading user data...',
    'stats.loadingSeasonProgress': 'Loading season progress...',
    'stats.loadingConstructorData': 'Loading constructor data...',
    'stats.successRate': 'Success Rate',
    'stats.accuracy': 'Accuracy',
    'stats.difficulty': 'Difficulty',
    'stats.totalScore': 'Total Score',
    'stats.correctPredictions': 'Correct Predictions',
    'stats.firstPlace': 'First Place',
    'stats.secondPlace': 'Second Place',
    'stats.thirdPlace': 'Third Place',
    'stats.fastestLap': 'Fastest Lap',
    'stats.driverOfDay': 'Driver of the Day',
    // Common
    'common.loading': 'Loading...',
    'common.save': 'Save',
    'common.error': 'Error',
    'common.success': 'Success',
    'common.back': '← Back',
    'common.notFound': 'Not Found',
    'common.pageNotFound': 'This page could not be found.',
    'common.backToHome': 'Back to Home',
    'common.language': 'Language',
    'common.points': 'points',
    'common.point': 'point',
    'common.selectDriver': 'Select a driver',
    'common.raceIdRequired': 'Race ID is required',
    'common.important': 'Important',
    'common.login': 'Login',
    'common.tba': 'TBA',

    // Common additional
    'common.next': 'Next',
    'common.previous': 'Previous',
    'common.cancel': 'Cancel',
    'common.close': 'Close',
    'common.at': 'at',
    'common.yes': 'Yes',
    'common.no': 'No',
    'common.ok': 'OK',
    'common.copiedToClipboard': 'Link copied to clipboard!',
    'common.seasonNotStarted': 'The Season Has Not Started Yet',
    'common.seasonNotStartedDescription':
      'The first race weekend has not started yet. Come back when the season begins!',
    'common.waitingForResults': 'Waiting for Race Results',
    'common.waitingForResultsDescription':
      'Scores will be updated after the race results have been processed. This can take up to an hour after the race finishes.',

    // Leaderboard (missing)
    'leaderboard.loginRequired': 'Login Required',
    'leaderboard.offSeason': 'Season {season} final standings',
    'leaderboard.offSeasonHint': 'The next season calendar has not been published yet.',

    // Leaderboard teaser
    'leaderboard.teaserTitle': 'Join the Competition',
    'leaderboard.teaserDescription': 'See where you rank against other F1 prediction champions',
    'leaderboard.teaserFeature1': 'Season standings and rankings',
    'leaderboard.teaserFeature2': 'Race-by-race leaderboards',
    'leaderboard.teaserFeature3': 'Track your climb to the top',

    // Stats (missing)
    'stats.loginRequired': 'Login Required',
    'stats.loginRequiredDescription': 'You need to be logged in to view the statistics.',

    // Stats teaser
    'stats.teaserTitle': 'Unlock Deep Insights',
    'stats.teaserDescription':
      'Access statistics and analytics on predictions, drivers, and circuits',
    'stats.teaserFeature1': 'Track your prediction accuracy',
    'stats.teaserFeature2': 'Driver and constructor trends',
    'stats.teaserFeature3': 'Compare with other players',

    // Profile
    'profile.notLoggedIn': 'You are not logged in.',
    'profile.account': 'Account',
    'profile.deleteDescription':
      'You can delete your account including all your predictions and scores.',
    'profile.deleteFailed': 'Deletion failed',
    'profile.deleteAccount': 'Delete my account',
    'profile.deleteConfirmation':
      'Type your full name exactly as shown below to confirm, then click "Confirm deletion". This action cannot be undone.',
    'profile.nameToType': 'Name to type',
    'profile.enterYourName': 'Enter your name',
    'profile.typeExactName': 'Type your exact name',
    'profile.copyPasteDisabled': 'Copy-paste is disabled for this field.',
    'profile.confirmDelete': 'Confirm deletion',
    'profile.deleting': 'Deleting...',
    'profile.notifications': 'Email notifications',
    'profile.raceReminders': 'Remind me before a deadline',
    'profile.raceRemindersDescription':
      'A single email a few hours before predictions close, only if you have not entered one yet.',
    'profile.preferencesFailed': 'Could not save your notification setting. Try again.',

    // Unsubscribe
    'unsubscribe.title': 'Reminder emails',
    'unsubscribe.confirm': 'Turn off the reminder before a prediction deadline?',
    'unsubscribe.submit': 'Turn off reminders',
    'unsubscribe.submitting': 'Turning off...',
    'unsubscribe.success': 'Done. You will no longer receive prediction reminders.',
    'unsubscribe.reEnableHint': 'You can switch them back on any time from your profile.',
    'unsubscribe.useProfile':
      'This link is invalid or has expired. You can also change the setting on your profile page.',
    'unsubscribe.toProfile': 'Go to my profile',

    // Nav
    'nav.loginWithFacebook': 'Login with Facebook',
    'nav.brand': 'Chatter Championship',
    'nav.brandShort': 'Chatter',

    // Authentication
    'auth.loginOrRegister': 'Login or register',
    'auth.login.title': 'Login',
    'auth.login.subtitle': 'Sign in with your email address, or use Facebook.',
    'auth.email': 'Email address',
    'auth.password': 'Password',
    'auth.name': 'Name',
    'auth.namePlaceholder': 'The name shown on the leaderboard',
    'auth.signIn': 'Sign in',
    'auth.signingIn': 'Signing in...',
    'auth.forgotPassword': 'Forgot your password?',
    'auth.noAccount': "Don't have an account yet?",
    'auth.createAccount': 'Create an account',
    'auth.haveAccount': 'Already have an account?',
    'auth.or': 'or',
    'auth.backToLogin': 'Back to login',

    'auth.register.title': 'Create an account',
    'auth.register.subtitle': 'No Facebook needed — an email address is enough.',
    'auth.confirmPassword': 'Repeat password',
    'auth.passwordHint': 'At least 10 characters. Length beats complexity.',
    'auth.acceptPrivacyBefore': 'I have read the ',
    'auth.acceptPrivacyLink': 'privacy statement',
    'auth.acceptPrivacyAfter': ' and agree to it.',
    'auth.privacyNote':
      'We store your name, email address and a hashed password. Your email address is only used to confirm your account and to reset your password — never for anything else, and never shared. You can delete your account and all its data at any time from your profile.',
    'auth.submitRegister': 'Create account',
    'auth.registering': 'Creating account...',

    'auth.checkMailbox.title': 'Check your mailbox',
    'auth.checkMailbox.body':
      'If this email address can be used, a message with a confirmation link is on its way. The link is valid for 24 hours.',
    'auth.resend': 'Send the link again',
    'auth.resending': 'Sending...',
    'auth.resent': 'If this email address can be used, a new link is on its way.',

    'auth.verify.title': 'Confirming your email address',
    'auth.verify.verifying': 'One moment...',
    'auth.verify.success': 'Your email address is confirmed. You are signed in.',
    'auth.verify.failed': 'This link is invalid or has expired.',
    'auth.verify.failedHint': 'Request a new link from the login page.',
    'auth.verify.missingToken': 'This link is incomplete. Open the link from the email again.',
    'auth.verify.continue': 'Continue',

    'auth.forgot.title': 'Forgot your password',
    'auth.forgot.subtitle':
      "Enter your email address and we'll send you a link to set a new password.",
    'auth.forgot.submit': 'Send link',
    'auth.forgot.sent':
      'If this email address can be used, a message with a reset link is on its way. The link is valid for one hour.',

    'auth.reset.title': 'Choose a new password',
    'auth.reset.newPassword': 'New password',
    'auth.reset.submit': 'Save password',
    'auth.reset.saving': 'Saving...',
    'auth.reset.success': 'Your password has been changed. You can sign in now.',

    'auth.error.invalidCredentials': 'Email address or password is incorrect.',
    'auth.error.emailNotVerified':
      'Confirm your email address first. Use the link in the email we sent you.',
    'auth.error.invalidToken': 'This link is invalid or has expired.',
    'auth.error.tooManyAttempts': 'Too many attempts. Try again in a few minutes.',
    'auth.error.passwordMismatch': 'The two passwords are not the same.',
    'auth.error.passwordTooShort': 'Use at least 10 characters.',
    'auth.error.acceptPrivacy': 'You can only register if you agree to the privacy statement.',
    'auth.error.generic': 'Something went wrong. Try again.',

    // Footer
    'footer.privacyPolicy': 'Privacy Policy',
    'footer.dataDeletion': 'Data Deletion',
    'footer.donate': 'Donate',
    'footer.copyright': 'Chatter Championship',

    // Donate
    'donate.title': 'Support F1 Chatter',
    'donate.subtitle': 'Help us keep the servers running!',
    'donate.why.title': 'Why donate?',
    'donate.why.description':
      'F1 Chatter is a free platform that runs on paid servers. Your donation helps cover the monthly costs to keep the platform online and available for everyone.',
    'donate.costs.title': 'What your donation covers',
    'donate.costs.hosting': 'Server hosting',
    'donate.costs.database': 'Secure data storage',
    'donate.costs.api': 'F1 data API access',
    'donate.costs.development': 'Domain and maintenance',
    'donate.button': 'Donate via Ko-fi',
    'donate.note':
      'Donations are voluntary and non-refundable. Every contribution, big or small, is greatly appreciated!',

    // Home (logged-in CTA)
    'home.viewRaces': 'View Upcoming Races',

    // Profile ranking
    'profile.seasonRanking': 'Season Ranking',
    'profile.noRankingYet': 'No ranking yet',
    'profile.noRankingDescription': 'Your ranking will appear after the first completed race.',
    'profile.viewLeaderboard': 'View Full Leaderboard',

    // Dashboard
    'home.welcome': 'Welcome back',
    'home.nextGrandPrix': 'Next Grand Prix',
    'home.calendar': 'Race calendar',
    'home.weekendSchedule': 'Weekend schedule',

    // Standings panel
    'standings.title': 'Standings',
    'standings.pos': 'Pos',
    'standings.participant': 'Participant',
    'standings.points': 'Pts',
    'standings.gap': 'Gap',
    'standings.change': 'Position change in the last race',
    'standings.you': 'You',
    'standings.viewAll': 'View all',
    'standings.participants': 'participants',
    'standings.empty': 'The standings appear after the first completed race.',
    'standings.yourPosition': 'Your position',
    'standings.yourPoints': 'Your points',
    'standings.gapToLeader': 'Gap to leader',

    // Prediction status
    'prediction.notYet': 'Not predicted yet',
    'prediction.notYetHint': 'Submit your prediction before the race starts to score points.',
    'prediction.reminderFor': 'for',
    'prediction.missed': 'Prediction missed',
    'prediction.missedHint': 'Predictions for this race are closed.',
    'prediction.submitted': 'Submitted',
    'prediction.change': 'Change prediction',
    'prediction.locked': 'Predictions are closed for this race.',
    'prediction.sprintMissing': 'You have not predicted the sprint race yet.',
    'prediction.open': 'Open',

    // Last race panel
    'lastRace.title': 'Last race',
    'lastRace.yourScore': 'Your score',
    'lastRace.noPrediction': 'You did not predict this race.',
  },
  nl: {
    // Navigation
    'nav.home': 'Home',
    'nav.races': 'Races',
    'nav.leaderboard': 'Ranglijst',
    'nav.logout': 'Uitloggen',
    'nav.stats': 'Statistieken',

    // Home page
    'home.title': 'Chatter Kampioenschap',
    'home.subtitle': 'Voorspel race-uitslagen en neem het op tegen je vrienden!',
    'home.loginToStart': 'Log in met Facebook om te beginnen met voorspellen',
    'home.howItWorks': 'Hoe het werkt',
    'home.noUpcomingRaces': 'Geen aankomende races gevonden.',
    'home.step1': 'Log in met je Facebook account om deel te nemen',
    'home.step2': 'Maak voorspellingen voor aankomende races voordat ze beginnen',
    'home.step3': 'Verdien punten op basis van de nauwkeurigheid van je voorspellingen',
    'home.step4': 'Neem het op tegen je vrienden en volg je positie gedurende het seizoen',

    // Races
    'races.upcomingRaces': 'Aankomende Races',
    'races.nextRace': 'Volgende Race',
    'races.completed': 'Voltooid',
    'races.inProgress': 'In Uitvoering',
    'races.upcoming': 'Aankomend',
    'races.date': 'Datum',
    'races.time': 'Tijd',
    'races.round': 'Ronde',
    'races.makePredict': 'Voorspelling Maken',
    'races.viewResults': 'Resultaten Bekijken',
    'races.viewRace': 'Race Bekijken',
    'races.details': 'Details',
    'races.viewAllRaces': 'Alle Races Bekijken',
    'races.notFound': 'De race die je zoekt bestaat niet.',
    'races.season': 'Seizoen',
    'races.title': 'F1 Races',
    'races.calendar': 'F1 Race Kalender',
    'races.pastRaces': 'Afgelopen Races',
    'races.noRacesFound': 'Geen Races Gevonden',
    'races.errorLoading': 'Er was een fout bij het laden van de racekalender.',
    'races.noUpcomingScheduled': 'Geen aankomende races gepland.',
    'races.noPastRaces': 'Geen afgelopen races gevonden.',
    'races.localTime': 'Lokale tijd',
    'races.timeRemaining': 'Tijd over om te voorspellen',
    'races.saveBeforeStart': 'Vergeet niet je voorspelling op te slaan voordat de race begint!',
    'races.sprintWeekend': 'Sprint Weekend',
    'races.sprint': 'Sprint',
    'races.sprintQualifying': 'Sprint Kwalificatie',
    'races.friday': 'Vrijdag',
    'races.saturday': 'Zaterdag',
    'races.sunday': 'Zondag',
    'races.race': 'Race',

    // Race detail
    'race.raceInfo': 'Race Informatie',
    'race.circuitInfo': 'Circuit Informatie',
    'race.raceSchedule': 'Race Schema',
    'race.weekendSchedule': 'Weekend Schema',
    'race.practiceSessions': 'Vrije Trainingen',
    'race.practice1': 'Vrije Training 1',
    'race.practice2': 'Vrije Training 2',
    'race.practice3': 'Vrije Training 3',
    'race.qualifying': 'Kwalificatie',
    'race.scheduleTBA': 'Schema TBA',
    'race.firstPlace': 'Eerste Plaats',
    'race.secondPlace': 'Tweede Plaats',
    'race.thirdPlace': 'Derde Plaats',
    'race.fastestLap': 'Snelste Ronde',
    'race.driverOfDay': 'Coureur van de Dag',
    'race.results': 'Race Resultaten',

    // Predictions
    'predict.title': 'Voorspelling Maken',
    'predict.back': '← Terug',
    'predict.yourPrediction': 'Jouw Voorspelling',
    'predict.makeFor': 'Maak je voorspelling voor de',
    'predict.raceComplete': 'Deze race is voltooid. Je kunt geen voorspellingen meer doen.',
    'predict.raceStarted': 'Deze race is al begonnen. Je kunt geen voorspellingen meer doen.',
    'predict.firstPlace': 'Eerste Plaats (5 punten)',
    'predict.firstPlaceShort': '1e Plaats',
    'predict.secondPlace': 'Tweede Plaats (3 punten)',
    'predict.secondPlaceShort': '2e Plaats',
    'predict.thirdPlace': 'Derde Plaats (1 punt)',
    'predict.thirdPlaceShort': '3e Plaats',
    'predict.fastestLap': 'Snelste Ronde (1 punt)',
    'predict.driverOfDay': 'Coureur van de Dag (1 punt)',
    'predict.submit': 'Voorspelling Indienen',
    'predict.howScoring': 'Hoe Scoring Werkt',
    'predict.loginRequired': 'Inloggen Vereist',
    'predict.needLogin': 'Je moet ingelogd zijn om voorspellingen te doen.',
    'predict.loginFacebook': 'Inloggen met Facebook',
    'predict.isComplete': 'is Voltooid',
    'predict.isInProgress': 'is Bezig',
    'predict.for1stPlace': 'voor het correct voorspellen van de 1e plaats',
    'predict.for2ndPlace': 'voor het correct voorspellen van de 2e plaats',
    'predict.for3rdPlace': 'voor het correct voorspellen van de 3e plaats',
    'predict.forFastestLap': 'voor het correct voorspellen van de snelste ronde',
    'predict.forDriverOfDay': 'voor het correct voorspellen van de coureur van de dag',
    'predict.canUpdateBeforeStart':
      'Je kunt je voorspelling bijwerken tot 5 minuten voor de race begint',
    'predict.noMorePredictions':
      'Het is niet meer mogelijk om voorspellingen in te dienen of te wijzigen!',
    'predict.saveError':
      'Er is een fout opgetreden bij het opslaan van je voorspelling. Probeer het opnieuw.',
    'predict.alreadySelected': 'Al gekozen voor',
    'predict.makePredictionFor': 'Maak je voorspelling voor',
    'predict.sprintWeekendInfo':
      'Dit race weekend omvat een sprint race op zaterdag en de hoofdrace op zondag.',
    'predict.sprintPrediction': 'Sprint Voorspelling',
    'predict.sprintPredictionInfo': 'Maak je voorspelling voor de sprint race (alleen top 3)',
    'predict.submitSprintPrediction': 'Sprint Voorspelling Indienen',
    'predict.racePrediction': 'Race Voorspelling',

    // Prediction teaser
    'predict.teaserTitle': 'Doe Je Voorspelling',
    'predict.teaserDescription': 'Voorspel racewinnaars, podiumplaatsen en speciale prijzen',
    'predict.teaserFeature1': 'Voorspel podiumplaatsen (1e, 2e, 3e)',
    'predict.teaserFeature2': 'Kies snelste ronde en Coureur van de Dag',
    'predict.teaserFeature3': 'Verdien tot 11 punten per race',

    // Prediction form
    'prediction.title': 'Maak Je Voorspelling',
    'prediction.subtitle': 'Voorspel de race uitkomst en verdien punten!',
    'prediction.firstPlace': '1e Plaats',
    'prediction.secondPlace': '2e Plaats',
    'prediction.thirdPlace': '3e Plaats',
    'prediction.fastestLap': 'Snelste Ronde',
    'prediction.driverOfDay': 'Coureur van de Dag',
    'prediction.selectDriver': 'Selecteer een coureur',
    'prediction.savePrediction': 'Voorspelling Opslaan',
    'prediction.predictionSaved': 'Voorspelling succesvol opgeslagen!',
    'prediction.errorSaving': 'Fout bij opslaan voorspelling. Probeer het opnieuw.',
    'prediction.alreadyPredicted': 'Je hebt al een voorspelling gedaan voor deze race.',
    'prediction.raceCompleted': 'Deze race is al voltooid.',
    'prediction.raceStarted': 'Deze race is al begonnen.',
    'prediction.timeRemaining': 'Tijd over om te voorspellen',
    'prediction.selectAll': 'Selecteer alle voorspellingen voordat je opslaat.',
    'prediction.yourPrediction': 'Jouw Voorspelling',
    'prediction.noPredictionYet': 'Nog Geen Voorspelling',
    'prediction.noPredictionCta':
      'Je hebt nog geen voorspelling gedaan voor deze race. Mis het niet!',
    'prediction.noPredictionMade': 'Je hebt geen voorspelling gedaan voor deze race.',
    'prediction.editPrediction': 'Voorspelling Bewerken',

    // Results
    'results.title': 'Voorspellingsresultaten',
    'results.notAvailable': 'Resultaten Niet Beschikbaar',
    'results.predictionPodium': 'Voorspellingspodium',
    'results.notCompleted': 'Deze race is nog niet voltooid.',
    'results.userScore': 'Jouw Score',
    'results.leaderboard': 'Ranglijst',
    'results.noPredictionsMade': 'Er zijn geen voorspellingen gedaan voor deze race.',
    'results.allResults': 'Alle Resultaten',
    'results.rank': 'Rang',
    'results.user': 'Gebruiker',
    'results.score': 'Score',
    'results.pts': 'ptn',

    // Results page
    'results.subtitle': 'Bekijk hoe je voorspellingen het hebben gedaan!',
    'results.yourScore': 'Jouw Score',
    'results.totalScore': 'Totaal Score',
    'results.correctPredictions': 'Correcte Voorspellingen',
    'results.incorrectPredictions': 'Incorrecte Voorspellingen',
    'results.noResults': 'Resultaten nog niet beschikbaar.',
    'results.loading': 'Resultaten laden...',

    // Leaderboard
    'leaderboard.title': 'Seizoensranglijst',
    'leaderboard.season': 'Seizoen',
    'leaderboard.yourPosition': 'Jouw positie',
    'leaderboard.of': 'van',
    'leaderboard.noResults': 'Nog geen verdere resultaten beschikbaar voor dit seizoen.',
    'leaderboard.noRaceResults': 'Geen verdere voorspellingen voor deze race gedaan.',
    'leaderboard.loginRequired': 'Inloggen Vereist',
    'leaderboard.offSeason': 'Eindstand seizoen {season}',
    'leaderboard.offSeasonHint': 'De kalender van het nieuwe seizoen is nog niet gepubliceerd.',
    'leaderboard.loginToView': 'Je moet ingelogd zijn om de ranglijst te bekijken.',
    // Champion hero (top drie)
    'leaderboard.championLeader': 'Kampioenschapsleider',
    'leaderboard.raceWinner': 'Racewinnaar',
    'leaderboard.pointsThisSeason': 'punten dit seizoen',
    'leaderboard.pointsThisRace': 'punten deze race',
    'leaderboard.second': 'Tweede',
    'leaderboard.third': 'Derde',
    'leaderboard.aheadOfSecond': '+{points} op P2',
    'leaderboard.averagePerRace': 'Gem. {points} per race',
    'leaderboard.racesCounted': '{count} races',
    'leaderboard.raceCounted': '{count} race',
    'leaderboard.participants': '{count} spelers',

    // Leaderboard teaser
    'leaderboard.teaserTitle': 'Doe Mee aan de Competitie',
    'leaderboard.teaserDescription': 'Zie waar je staat tussen andere F1 voorspellingskampioenen',
    'leaderboard.teaserFeature1': 'Seizoen ranglijst en klassementen',
    'leaderboard.teaserFeature2': 'Race-voor-race ranglijsten',
    'leaderboard.teaserFeature3': 'Volg je klim naar de top',
    'leaderboard.checkBack': 'Kom terug nadat races zijn voltooid!',
    'leaderboard.position': 'Positie',
    'leaderboard.user': 'Gebruiker',
    'leaderboard.points': 'Punten',
    'leaderboard.you': 'Jij',
    'leaderboard.viewMode': 'Weergave Modus',
    'leaderboard.seasonTotal': 'Seizoen Totaal',
    'leaderboard.raceResults': 'Race Resultaten',
    'leaderboard.progress': 'Verloop',
    'leaderboard.progressTitle': 'Titelstrijd door het seizoen',
    'leaderboard.progressSubtitle': 'De stand na elke verreden race.',
    'leaderboard.progressYou': 'Jij',
    'leaderboard.progressOthers': 'Andere spelers',
    'leaderboard.progressTable': 'Toon de cijfers als tabel',
    'leaderboard.progressErrorTitle': 'De grafiek kon niet worden geladen',
    'leaderboard.progressErrorDescription':
      'Er ging iets mis bij het ophalen van de seizoensstand. Probeer het zo nog eens.',
    'leaderboard.noCompletedRaces': 'Geen voltooide races beschikbaar.',
    'leaderboard.raceNotCompleted': 'Deze race is nog niet voltooid.',
    'leaderboard.change': 'Verandering',
    'leaderboard.selectRace': 'Selecteer race',

    // Leaderboard page
    'leaderboard.subtitle': 'Volg je prestaties tegen andere gebruikers',
    'leaderboard.score': 'Score',
    'leaderboard.noData': 'Geen ranglijst gegevens beschikbaar.',
    'leaderboard.race': 'Race',
    'leaderboard.overall': 'Algemeen',
    'leaderboard.loading': 'Ranglijst laden...',
    'leaderboard.error': 'Fout bij laden ranglijst gegevens.',

    // Statistics
    'stats.title': 'F1 Chatter Statistieken',
    'stats.titleSuffix': 'Chatter Statistieken',
    'stats.subtitle':
      'Bekijk gedetailleerde analyses en inzichten over voorspellingen en prestaties',
    'stats.overview': 'Overzicht',
    'stats.driverPerformance': 'Coureur Prestaties',
    'stats.predictionAccuracy': 'Voorspellingsnauwkeurigheid',
    'stats.circuitDifficulty': 'Circuit Moeilijkheid',
    'stats.userComparison': 'Gebruiker Vergelijking',
    'stats.seasonProgress': 'Seizoen Voortgang',
    'stats.constructorPerformance': 'Constructeur Prestaties',
    'stats.totalUsers': 'Totaal Gebruikers',
    'stats.completedRaces': 'Voltooide Races',
    'stats.totalPredictions': 'Totaal Voorspellingen',
    'stats.averageScore': 'Gemiddelde Score',
    'stats.mostPredictedDriver': 'Meest Voorspelde Coureur',
    'stats.driverCode': 'Coureur Code',
    'stats.noDataAvailable': 'Geen Data Beschikbaar',
    'stats.startPredicting': 'Begin met voorspellingen maken om statistieken hier te zien!',
    'stats.driverSuccessRates': 'Coureur Succespercentages',
    'stats.podiumFinishes': 'Podium Finishes',
    'stats.totalPredictionsPerDriver': 'Totaal Voorspellingen per Coureur',
    'stats.predictionAccuracyByType': 'Voorspellingsnauwkeurigheid per Type',
    'stats.accuracyRadarChart': 'Nauwkeurigheid Radar Grafiek',
    'stats.circuitDifficultyLowerAccuracy':
      'Circuit Moeilijkheid (Lagere Nauwkeurigheid = Hogere Moeilijkheid)',
    'stats.circuitAccuracy': 'Circuit Nauwkeurigheid',
    'stats.predictionsPerCircuit': 'Voorspellingen per Circuit',
    'stats.userTotalScores': 'Gebruiker Totale Scores',
    'stats.userAccuracy': 'Gebruiker Nauwkeurigheid',
    'stats.averageScorePerUser': 'Gemiddelde Score per Gebruiker',
    'stats.seasonProgressAccuracy': 'Seizoen Voortgang - Nauwkeurigheid in de Tijd',
    'stats.averageScoreProgression': 'Gemiddelde Score Voortgang',
    'stats.constructorSuccessRates': 'Constructeur Succespercentages',
    'stats.correctPredictionsByConstructor': 'Correcte Voorspellingen per Constructeur',
    'stats.totalPredictionsByConstructor': 'Totaal Voorspellingen per Constructeur',
    'stats.loadingOverview': 'Overzicht laden...',
    'stats.loadingDriverStatistics': 'Coureur statistieken laden...',
    'stats.loadingAccuracyData': 'Nauwkeurigheid data laden...',
    'stats.loadingCircuitData': 'Circuit data laden...',
    'stats.loadingUserData': 'Gebruiker data laden...',
    'stats.loadingSeasonProgress': 'Seizoen voortgang laden...',
    'stats.loadingConstructorData': 'Constructeur data laden...',
    'stats.successRate': 'Succespercentage',
    'stats.accuracy': 'Nauwkeurigheid',
    'stats.difficulty': 'Moeilijkheid',
    'stats.totalScore': 'Totale Score',
    'stats.correctPredictions': 'Correcte Voorspellingen',
    'stats.firstPlace': 'Eerste Plaats',
    'stats.secondPlace': 'Tweede Plaats',
    'stats.thirdPlace': 'Derde Plaats',
    'stats.fastestLap': 'Snelste Ronde',
    'stats.driverOfDay': 'Coureur van de Dag',
    'stats.loading': 'Statistieken laden...',
    'stats.error': 'Fout bij laden statistieken.',
    'stats.noData': 'Geen statistieken beschikbaar.',
    'stats.loginRequired': 'Inloggen Vereist',
    'stats.loginRequiredDescription': 'Je moet ingelogd zijn om de statistieken te bekijken.',

    // Stats teaser
    'stats.teaserTitle': 'Ontgrendel Diepgaande Inzichten',
    'stats.teaserDescription':
      'Krijg toegang tot statistieken over voorspellingen, coureurs en circuits',
    'stats.teaserFeature1': 'Volg je voorspellingsnauwkeurigheid',
    'stats.teaserFeature2': 'Coureur- en constructeurtrends',
    'stats.teaserFeature3': 'Vergelijk met andere spelers',

    // Common
    'common.loading': 'Laden...',
    'common.save': 'Opslaan',
    'common.error': 'Fout',
    'common.success': 'Succes',
    'common.back': '← Terug',
    'common.notFound': 'Niet Gevonden',
    'common.pageNotFound': 'Deze pagina kon niet worden gevonden.',
    'common.backToHome': 'Terug naar Home',
    'common.language': 'Taal',
    'common.points': 'punten',
    'common.point': 'punt',
    'common.selectDriver': 'Selecteer een coureur',
    'common.raceIdRequired': 'Race ID is vereist',
    'common.important': 'Belangrijk',
    'common.login': 'Inloggen',
    'common.tba': 'Nog niet bekend',
    'common.next': 'Volgende',
    'common.previous': 'Vorige',
    'common.cancel': 'Annuleren',
    'common.close': 'Sluiten',
    'common.at': 'om',
    'common.yes': 'Ja',
    'common.no': 'Nee',
    'common.ok': 'OK',
    'common.copiedToClipboard': 'Link gekopieerd naar klembord!',
    'common.seasonNotStarted': 'Het Seizoen is Nog Niet Gestart',
    'common.seasonNotStartedDescription':
      'Het eerste raceweekend is nog niet begonnen. Kom terug wanneer het seizoen begint!',
    'common.waitingForResults': 'Wachten op de Uitslag van de Race',
    'common.waitingForResultsDescription':
      'De scores worden bijgewerkt nadat de race-uitslagen zijn verwerkt. Dit kan tot een uur duren na afloop van de race.',

    // Profile
    'profile.notLoggedIn': 'Je bent niet ingelogd.',
    'profile.account': 'Account',
    'profile.deleteDescription':
      'Je kunt je account verwijderen inclusief al je voorspellingen en scores.',
    'profile.deleteFailed': 'Verwijderen mislukt',
    'profile.deleteAccount': 'Verwijder mijn account',
    'profile.deleteConfirmation':
      'Typ ter bevestiging je volledige naam exact zoals hieronder weergegeven en klik daarna op "Bevestig verwijderen". Deze actie kan niet ongedaan worden gemaakt.',
    'profile.nameToType': 'Te typen naam',
    'profile.enterYourName': 'Voer je naam in',
    'profile.typeExactName': 'Typ exact je naam',
    'profile.copyPasteDisabled': 'Kopieer-plakken is uitgeschakeld voor dit veld.',
    'profile.confirmDelete': 'Bevestig verwijderen',
    'profile.deleting': 'Verwijderen...',
    'profile.notifications': 'E-mailmeldingen',
    'profile.raceReminders': 'Herinner me voor een deadline',
    'profile.raceRemindersDescription':
      'Eén e-mail een paar uur voordat de voorspellingen sluiten, alleen als je er nog geen hebt ingevuld.',
    'profile.preferencesFailed': 'Instelling kon niet worden opgeslagen. Probeer het opnieuw.',

    // Unsubscribe
    'unsubscribe.title': 'Herinneringsmails',
    'unsubscribe.confirm': 'De herinnering voor een voorspel-deadline uitzetten?',
    'unsubscribe.submit': 'Herinneringen uitzetten',
    'unsubscribe.submitting': 'Uitzetten...',
    'unsubscribe.success': 'Gelukt. Je ontvangt geen herinneringen meer.',
    'unsubscribe.reEnableHint': 'Je kunt ze altijd weer aanzetten via je profiel.',
    'unsubscribe.useProfile':
      'Deze link is ongeldig of verlopen. Je kunt de instelling ook op je profielpagina wijzigen.',
    'unsubscribe.toProfile': 'Naar mijn profiel',

    // Nav
    'nav.loginWithFacebook': 'Inloggen met Facebook',
    'nav.brand': 'Chatter Kampioenschap',
    'nav.brandShort': 'Chatter',

    // Authenticatie
    'auth.loginOrRegister': 'Inloggen of registreren',
    'auth.login.title': 'Inloggen',
    'auth.login.subtitle': 'Log in met je e-mailadres, of gebruik Facebook.',
    'auth.email': 'E-mailadres',
    'auth.password': 'Wachtwoord',
    'auth.name': 'Naam',
    'auth.namePlaceholder': 'De naam die op de ranglijst komt te staan',
    'auth.signIn': 'Inloggen',
    'auth.signingIn': 'Bezig met inloggen...',
    'auth.forgotPassword': 'Wachtwoord vergeten?',
    'auth.noAccount': 'Nog geen account?',
    'auth.createAccount': 'Account aanmaken',
    'auth.haveAccount': 'Heb je al een account?',
    'auth.or': 'of',
    'auth.backToLogin': 'Terug naar inloggen',

    'auth.register.title': 'Account aanmaken',
    'auth.register.subtitle': 'Facebook is niet nodig — een e-mailadres is genoeg.',
    'auth.confirmPassword': 'Wachtwoord herhalen',
    'auth.passwordHint': 'Minimaal 10 tekens. Lengte telt zwaarder dan ingewikkeldheid.',
    'auth.acceptPrivacyBefore': 'Ik heb de ',
    'auth.acceptPrivacyLink': 'privacyverklaring',
    'auth.acceptPrivacyAfter': ' gelezen en ga ermee akkoord.',
    'auth.privacyNote':
      'We bewaren je naam, e-mailadres en een versleuteld wachtwoord. Je e-mailadres gebruiken we alleen om je account te bevestigen en je wachtwoord te herstellen — nergens anders voor, en we delen het niet. Je kunt je account en alle gegevens op elk moment vanaf je profiel verwijderen.',
    'auth.submitRegister': 'Account aanmaken',
    'auth.registering': 'Bezig met aanmaken...',

    'auth.checkMailbox.title': 'Kijk in je mailbox',
    'auth.checkMailbox.body':
      'Als dit e-mailadres bruikbaar is, is er een bericht met een bevestigingslink onderweg. De link is 24 uur geldig.',
    'auth.resend': 'Stuur de link opnieuw',
    'auth.resending': 'Bezig met versturen...',
    'auth.resent': 'Als dit e-mailadres bruikbaar is, is er een nieuwe link onderweg.',

    'auth.verify.title': 'E-mailadres bevestigen',
    'auth.verify.verifying': 'Een moment...',
    'auth.verify.success': 'Je e-mailadres is bevestigd. Je bent ingelogd.',
    'auth.verify.failed': 'Deze link is ongeldig of verlopen.',
    'auth.verify.failedHint': 'Vraag een nieuwe link aan via de inlogpagina.',
    'auth.verify.missingToken': 'Deze link is niet compleet. Open de link uit de e-mail opnieuw.',
    'auth.verify.continue': 'Verder',

    'auth.forgot.title': 'Wachtwoord vergeten',
    'auth.forgot.subtitle':
      'Vul je e-mailadres in, dan sturen we je een link om een nieuw wachtwoord in te stellen.',
    'auth.forgot.submit': 'Stuur link',
    'auth.forgot.sent':
      'Als dit e-mailadres bruikbaar is, is er een bericht met een herstellink onderweg. De link is een uur geldig.',

    'auth.reset.title': 'Kies een nieuw wachtwoord',
    'auth.reset.newPassword': 'Nieuw wachtwoord',
    'auth.reset.submit': 'Wachtwoord opslaan',
    'auth.reset.saving': 'Bezig met opslaan...',
    'auth.reset.success': 'Je wachtwoord is gewijzigd. Je kunt nu inloggen.',

    'auth.error.invalidCredentials': 'E-mailadres of wachtwoord klopt niet.',
    'auth.error.emailNotVerified':
      'Bevestig eerst je e-mailadres. Gebruik de link uit de e-mail die we je stuurden.',
    'auth.error.invalidToken': 'Deze link is ongeldig of verlopen.',
    'auth.error.tooManyAttempts': 'Te veel pogingen. Probeer het over een paar minuten opnieuw.',
    'auth.error.passwordMismatch': 'De twee wachtwoorden zijn niet hetzelfde.',
    'auth.error.passwordTooShort': 'Gebruik minimaal 10 tekens.',
    'auth.error.acceptPrivacy':
      'Je kunt alleen registreren als je akkoord gaat met de privacyverklaring.',
    'auth.error.generic': 'Er ging iets mis. Probeer het opnieuw.',

    // Footer
    'footer.privacyPolicy': 'Privacybeleid',
    'footer.dataDeletion': 'Gegevens verwijderen',
    'footer.donate': 'Doneren',
    'footer.copyright': 'Chatter Kampioenschap',

    // Donate
    'donate.title': 'Steun F1 Chatter',
    'donate.subtitle': 'Help ons de servers draaiende te houden!',
    'donate.why.title': 'Waarom doneren?',
    'donate.why.description':
      'F1 Chatter is een gratis platform dat draait op betaalde servers. Je donatie helpt de maandelijkse kosten te dekken om het platform online en beschikbaar te houden voor iedereen.',
    'donate.costs.title': 'Waar je donatie aan bijdraagt',
    'donate.costs.hosting': 'Server hosting',
    'donate.costs.database': 'Veilige gegevensopslag',
    'donate.costs.api': 'F1 data API toegang',
    'donate.costs.development': 'Domein en onderhoud',
    'donate.button': 'Doneer via Ko-fi',
    'donate.note':
      'Donaties zijn vrijwillig en niet restitueerbaar. Elke bijdrage, groot of klein, wordt enorm gewaardeerd!',

    // Home (logged-in CTA)
    'home.viewRaces': 'Bekijk aankomende races',

    // Profile ranking
    'profile.seasonRanking': 'Seizoensranglijst',
    'profile.noRankingYet': 'Nog geen ranglijst',
    'profile.noRankingDescription': 'Je ranglijst verschijnt na de eerste voltooide race.',
    'profile.viewLeaderboard': 'Bekijk volledige ranglijst',

    // Dashboard
    'home.welcome': 'Welkom terug',
    'home.nextGrandPrix': 'Volgende Grand Prix',
    'home.calendar': 'Racekalender',
    'home.weekendSchedule': 'Weekendschema',

    // Standings panel
    'standings.title': 'Klassement',
    'standings.pos': 'Pos',
    'standings.participant': 'Deelnemer',
    'standings.points': 'Ptn',
    'standings.gap': 'Verschil',
    'standings.change': 'Positiewijziging in de laatste race',
    'standings.you': 'Jij',
    'standings.viewAll': 'Bekijk alles',
    'standings.participants': 'deelnemers',
    'standings.empty': 'Het klassement verschijnt na de eerste voltooide race.',
    'standings.yourPosition': 'Jouw positie',
    'standings.yourPoints': 'Jouw punten',
    'standings.gapToLeader': 'Achterstand',

    // Prediction status
    'prediction.notYet': 'Nog niet voorspeld',
    'prediction.notYetHint': 'Lever je voorspelling in voordat de race begint om punten te scoren.',
    'prediction.reminderFor': 'voor',
    'prediction.missed': 'Voorspelling gemist',
    'prediction.missedHint': 'Voorspellen voor deze race is gesloten.',
    'prediction.submitted': 'Ingevuld',
    'prediction.change': 'Voorspelling wijzigen',
    'prediction.locked': 'Voorspellen is gesloten voor deze race.',
    'prediction.sprintMissing': 'Je hebt de sprintrace nog niet voorspeld.',
    'prediction.open': 'Open',

    // Last race panel
    'lastRace.title': 'Laatste race',
    'lastRace.yourScore': 'Jouw score',
    'lastRace.noPrediction': 'Je hebt deze race niet voorspeld.',
  },
};

export function LanguageProvider({ children }: { children: ReactNode }) {
  const [language, setLanguageState] = useState<Language>(() => {
    // Try to get language from localStorage
    const savedLanguage = localStorage.getItem('language') as Language | null;
    // Default to browser language if Dutch, otherwise English
    const browserLang = navigator.language.split('-')[0];
    return savedLanguage || (browserLang === 'nl' ? 'nl' : 'en');
  });

  // Save language preference to localStorage when it changes
  useEffect(() => {
    localStorage.setItem('language', language);
  }, [language]);

  const setLanguage = useCallback((lang: Language) => {
    setLanguageState(lang);
  }, []);

  // Translation function
  const t = useCallback(
    (key: string): string => {
      return translations[language][key] || key;
    },
    [language]
  );

  const value = useMemo<LanguageContextType>(
    () => ({
      language,
      setLanguage,
      t,
    }),
    [language, setLanguage, t]
  );

  return <LanguageContext.Provider value={value}>{children}</LanguageContext.Provider>;
}

export function useLanguage() {
  const context = useContext(LanguageContext);
  if (context === undefined) {
    throw new Error('useLanguage must be used within a LanguageProvider');
  }
  return context;
}
