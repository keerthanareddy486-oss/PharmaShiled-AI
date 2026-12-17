"use strict";

document.addEventListener("DOMContentLoaded", () => {
  const sidebar = document.getElementById("voice-sidebar");
  const menuToggle = document.getElementById("voice-menu-toggle");
  const sidebarScrim = document.getElementById("voice-sidebar-scrim");
  const languageSelect = document.getElementById("voice-language");
  const assistantAnswer = document.getElementById("assistant-answer");
  const speechStatus = document.getElementById("speech-status");
  const speechInterim = document.getElementById("recognition-interim");
  const speechStartButton = document.getElementById("start-speech-input");
  const speechStopButton = document.getElementById("stop-speech-input");
  const recordingStatus = document.getElementById("recording-status");
  const recordingStatusRow = document.querySelector(".recording-status-row");
  const recordingIndicator = document.getElementById("recording-indicator");
  const recordingTimer = document.getElementById("recording-timer");
  const startRecordingButton = document.getElementById("start-recording");
  const stopRecordingButton = document.getElementById("stop-recording");
  const playRecordingButton = document.getElementById("play-recording");
  const recordAgainButton = document.getElementById("record-again");
  const uploadAudioButton = document.getElementById("upload-audio");
  const audioFileInput = document.getElementById("audio-file-input");
  const audioFileName = document.getElementById("audio-file-name");
  const playback = document.getElementById("recording-playback");
  const confirmationPanel = document.getElementById("confirmation-panel");
  const confirmationAnswers = document.getElementById("confirmation-answers");
  const confirmationAudio = document.getElementById("confirmation-audio");
  const assistantPanel = document.getElementById("voice-assistant");
  const manualForm = document.getElementById("manual-report-form");
  const sessionReportList = document.getElementById("session-report-list");
  const submittedReportsPanel = document.getElementById("submitted-reports");
  const confirmSubmitButton = document.getElementById("confirm-and-submit");
  const confirmRecordingNote = document.getElementById("confirm-recording-note");
  const voiceMetadataForm = document.getElementById("voice-report-metadata");
  const answers = ["", "", "", ""];
  const questions = [
    "Which medicine did you take?",
    "What problem did you experience?",
    "When did the problem start?",
    "How long did the problem continue?",
  ];
  let currentQuestion = 0;
  let recognition = null;
  let mediaRecorder = null;
  let microphoneStream = null;
  let audioBlob = null;
  let audioObjectUrl = null;
  let recordingStartedAt = 0;
  let recordingTimerId = null;
  let isRequestingMicrophone = false;
  let speechRecognitionBaseText = "";
  let latestInterimTranscript = "";
  let isLeavingPage = false;
  let recordingState = "idle";

  const today = new Date();
  const reactionDateInput = document.getElementById("voice-reaction-date");
  reactionDateInput.max = new Date(today.getTime() - today.getTimezoneOffset() * 60000).toISOString().slice(0, 10);

  function closeSidebar() {
    sidebar.classList.remove("is-open");
    sidebarScrim.classList.remove("is-visible");
    menuToggle.setAttribute("aria-expanded", "false");
  }

  menuToggle.addEventListener("click", () => {
    const isOpen = sidebar.classList.toggle("is-open");
    sidebarScrim.classList.toggle("is-visible", isOpen);
    menuToggle.setAttribute("aria-expanded", String(isOpen));
  });

  voiceMetadataForm.addEventListener("submit", (event) => {
    event.preventDefault();
    confirmSubmitButton.click();
  });
  sidebarScrim.addEventListener("click", closeSidebar);
  sidebar.querySelectorAll(".nav-link").forEach((link) => link.addEventListener("click", closeSidebar));

  function speakText(text, statusElement) {
    if (!("speechSynthesis" in window) || !("SpeechSynthesisUtterance" in window)) {
      statusElement.textContent = "Spoken playback is not supported in this browser.";
      return;
    }
    if (!text.trim()) {
      statusElement.textContent = "There is no captured information to read yet.";
      return;
    }

    window.speechSynthesis.cancel();
    const utterance = new SpeechSynthesisUtterance(text);
    utterance.lang = languageSelect.value;
    utterance.rate = 0.94;
    const matchingVoice = window.speechSynthesis.getVoices().find((voice) => voice.lang.toLowerCase() === languageSelect.value.toLowerCase());
    if (matchingVoice) utterance.voice = matchingVoice;
    utterance.onerror = () => {
      statusElement.textContent = "Spoken playback could not start. You can continue by reading or typing.";
    };
    window.speechSynthesis.speak(utterance);
    statusElement.textContent = "Speaking in the selected language. You can continue at any time.";
  }

  document.getElementById("read-instructions").addEventListener("click", () => {
    speakText(`Choose a language. ${questions[currentQuestion]} Speak your answer or type it. You can skip any question you do not know.`, speechStatus);
  });
  document.getElementById("speak-current-question").addEventListener("click", () => {
    speakText(questions[currentQuestion], speechStatus);
  });
  document.getElementById("read-captured-answers").addEventListener("click", () => {
    saveCurrentAnswer();
    const summary = questions.map((question, index) => `${question} ${answers[index].trim() || "Not provided."}`).join(" ");
    speakText(summary, speechStatus);
  });

  function renderQuestion() {
    document.getElementById("question-number").textContent = `QUESTION ${currentQuestion + 1}`;
    document.getElementById("assistant-step-badge").textContent = `STEP ${currentQuestion + 1} OF ${questions.length}`;
    document.getElementById("assistant-question").textContent = questions[currentQuestion];
    document.getElementById("assistant-progress-fill").style.width = `${((currentQuestion + 1) / questions.length) * 100}%`;
    assistantAnswer.value = answers[currentQuestion];
    document.getElementById("previous-question").disabled = currentQuestion === 0;
    document.getElementById("next-question").innerHTML = currentQuestion === questions.length - 1
      ? 'Review answers <span aria-hidden="true">→</span>'
      : 'Next question <span aria-hidden="true">→</span>';
    speechInterim.textContent = "";
  }

  function saveCurrentAnswer() {
    answers[currentQuestion] = assistantAnswer.value.trim();
  }

  function stopSpeechRecognition(statusMessage) {
    const interim = latestInterimTranscript.trim();
    if (interim) {
      assistantAnswer.value = [assistantAnswer.value.trim(), interim].filter(Boolean).join(" ");
      answers[currentQuestion] = assistantAnswer.value.trim();
      latestInterimTranscript = "";
    }
    const activeRecognition = recognition;
    recognition = null;
    speechStartButton.classList.remove("is-listening");
    speechStartButton.querySelector("span").textContent = "Start voice answer";
    speechStopButton.disabled = true;
    speechInterim.textContent = "";
    if (activeRecognition) {
      activeRecognition.onend = null;
      try {
        activeRecognition.stop();
      } catch (error) {
        if (error.name !== "InvalidStateError") throw error;
      }
    }
    if (statusMessage) speechStatus.textContent = statusMessage;
  }

  speechStartButton.addEventListener("click", () => {
    if (recognition) return;
    const SpeechRecognition = window.SpeechRecognition || window.webkitSpeechRecognition;
    if (!SpeechRecognition) {
      speechStatus.textContent = "Speech recognition is not available in this browser. Type your answer or use the manual form below.";
      return;
    }

    const activeRecognition = new SpeechRecognition();
    recognition = activeRecognition;
    speechRecognitionBaseText = assistantAnswer.value.trim();
    latestInterimTranscript = "";
    activeRecognition.lang = languageSelect.value;
    activeRecognition.interimResults = true;
    activeRecognition.continuous = true;
    activeRecognition.onstart = () => {
      speechStartButton.classList.add("is-listening");
      speechStartButton.querySelector("span").textContent = "Listening…";
      speechStopButton.disabled = false;
      speechStatus.textContent = "Listening for your answer. Stop listening when you are finished; audio recording is independent.";
    };
    activeRecognition.onresult = (event) => {
      const finalParts = [];
      const interimParts = [];
      for (let index = 0; index < event.results.length; index += 1) {
        const transcript = event.results[index][0].transcript.trim();
        if (!transcript) continue;
        if (event.results[index].isFinal) finalParts.push(transcript);
        else interimParts.push(transcript);
      }
      const finalText = finalParts.join(" ");
      latestInterimTranscript = interimParts.join(" ");
      assistantAnswer.value = [speechRecognitionBaseText, finalText].filter(Boolean).join(" ");
      speechInterim.textContent = latestInterimTranscript ? `Hearing: ${latestInterimTranscript}` : "";
      if (finalText) {
        answers[currentQuestion] = assistantAnswer.value.trim();
        speechStatus.textContent = "Voice text captured. Review or edit it before continuing.";
      }
    };
    activeRecognition.onerror = (event) => {
      const message = event.error === "not-allowed" || event.error === "service-not-allowed"
        ? "Microphone permission was denied for speech recognition. Your captured text is preserved; type your answer or use manual reporting."
        : `Speech recognition stopped (${event.error}). Any captured text is preserved. You can type or try again.`;
      speechStatus.textContent = message;
      stopSpeechRecognition();
    };
    activeRecognition.onend = () => {
      if (recognition !== activeRecognition) return;
      const interim = latestInterimTranscript.trim();
      if (interim) assistantAnswer.value = [assistantAnswer.value.trim(), interim].filter(Boolean).join(" ");
      latestInterimTranscript = "";
      recognition = null;
      speechStartButton.classList.remove("is-listening");
      speechStartButton.querySelector("span").textContent = "Start voice answer";
      speechStopButton.disabled = true;
      speechInterim.textContent = "";
      answers[currentQuestion] = assistantAnswer.value.trim();
      speechStatus.textContent = "Voice input ended. Your text is preserved; continue when ready.";
    };

    try {
      activeRecognition.start();
    } catch (error) {
      recognition = null;
      speechStartButton.classList.remove("is-listening");
      speechStopButton.disabled = true;
      speechStatus.textContent = error.name === "NotAllowedError"
        ? "Microphone permission was denied. Your typed answer is unchanged."
        : `Speech recognition could not start (${error.name}). Your typed answer is unchanged.`;
    }
  });

  speechStopButton.addEventListener("click", () => {
    if (!recognition) return;
    answers[currentQuestion] = assistantAnswer.value.trim();
    stopSpeechRecognition("Listening stopped. Your captured text is preserved.");
  });

  languageSelect.addEventListener("change", () => {
    if (recognition) {
      answers[currentQuestion] = assistantAnswer.value.trim();
      stopSpeechRecognition("Language changed. Captured text is preserved; start voice input again to use the new language.");
    }
    if ("speechSynthesis" in window) window.speechSynthesis.cancel();
  });

  document.getElementById("next-question").addEventListener("click", () => {
    if (recognition) stopSpeechRecognition("Listening stopped. Your captured text is preserved.");
    saveCurrentAnswer();
    if (currentQuestion < questions.length - 1) {
      currentQuestion += 1;
      renderQuestion();
      assistantAnswer.focus();
    } else {
      showConfirmation();
    }
  });
  document.getElementById("previous-question").addEventListener("click", () => {
    if (recognition) stopSpeechRecognition("Listening stopped. Your captured text is preserved.");
    saveCurrentAnswer();
    if (currentQuestion > 0) {
      currentQuestion -= 1;
      renderQuestion();
      assistantAnswer.focus();
    }
  });
  document.getElementById("skip-question").addEventListener("click", () => {
    if (recognition) stopSpeechRecognition("Listening stopped. Your captured text is preserved.");
    answers[currentQuestion] = assistantAnswer.value.trim();
    if (currentQuestion < questions.length - 1) {
      currentQuestion += 1;
      renderQuestion();
      assistantAnswer.focus();
    } else {
      showConfirmation();
    }
  });

  function setRecordingStatus(message, state) {
    recordingState = state;
    const isBusy = state === "recording" || state === "requesting" || state === "stopping";
    recordingStatus.textContent = message;
    recordingStatusRow.classList.toggle("is-recording", state === "recording");
    recordingIndicator.setAttribute("aria-label", state === "recording" ? "Recording in progress" : "Recording idle");
    startRecordingButton.classList.toggle("is-recording", state === "recording");
    startRecordingButton.disabled = isBusy;
    stopRecordingButton.disabled = state !== "recording";
    playRecordingButton.disabled = !audioBlob || isBusy;
    recordAgainButton.disabled = isBusy;
    uploadAudioButton.disabled = isBusy;
    audioFileInput.disabled = isBusy;
    startRecordingButton.querySelector("span").textContent = state === "recording" ? "Recording…" : "Start Recording";
    if (!confirmationPanel.hidden) {
      confirmSubmitButton.disabled = isBusy;
      confirmRecordingNote.hidden = !isBusy;
    }
  }

  function updateTimer() {
    const elapsedSeconds = Math.floor((Date.now() - recordingStartedAt) / 1000);
    const minutes = String(Math.floor(elapsedSeconds / 60)).padStart(2, "0");
    const seconds = String(elapsedSeconds % 60).padStart(2, "0");
    recordingTimer.textContent = `${minutes}:${seconds}`;
    recordingTimer.setAttribute("aria-label", `${minutes} minutes ${seconds} seconds`);
  }

  function releaseMicrophone(stream = microphoneStream) {
    if (!stream) return;
    stream.getTracks().forEach((track) => track.stop());
    if (microphoneStream === stream) microphoneStream = null;
  }

  function clearAudioPreview() {
    if (audioObjectUrl) {
      URL.revokeObjectURL(audioObjectUrl);
      audioObjectUrl = null;
    }
    audioBlob = null;
    playback.pause();
    playback.removeAttribute("src");
    playback.hidden = true;
    audioFileName.textContent = "No audio recording or file selected.";
    playRecordingButton.disabled = true;
    confirmationAudio.textContent = "";
    if (!confirmationPanel.hidden) renderConfirmation();
  }

  function showAudioPreview(blob, filename, message) {
    if (!blob || blob.size === 0) {
      clearAudioPreview();
      setRecordingStatus("No audio data was captured. Try recording again or upload an audio file.", "idle");
      return;
    }
    if (audioObjectUrl) URL.revokeObjectURL(audioObjectUrl);
    audioBlob = blob;
    audioObjectUrl = URL.createObjectURL(blob);
    playback.src = audioObjectUrl;
    playback.hidden = false;
    audioFileName.textContent = `${filename} · ${(blob.size / 1024).toFixed(0)} KB`;
    playRecordingButton.disabled = false;
    setRecordingStatus(message, "ready");
    if (!confirmationPanel.hidden) renderConfirmation();
  }

  function startElapsedTimer() {
    window.clearInterval(recordingTimerId);
    recordingStartedAt = Date.now();
    updateTimer();
    recordingTimerId = window.setInterval(updateTimer, 250);
  }

  function stopElapsedTimer() {
    window.clearInterval(recordingTimerId);
    recordingTimerId = null;
    if (recordingStartedAt) updateTimer();
  }

  async function startRecording() {
    if (isRequestingMicrophone || (mediaRecorder && mediaRecorder.state === "recording")) return;
    if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia || !window.MediaRecorder) {
      setRecordingStatus("Audio recording is not supported in this browser. You can use speech input or manual reporting.", "idle");
      document.getElementById("audio-support-note").textContent = "Recording requires MediaRecorder, microphone access, and a secure context such as HTTPS or localhost.";
      return;
    }

    isRequestingMicrophone = true;
    setRecordingStatus("Requesting microphone permission…", "requesting");
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ audio: true });
      microphoneStream = stream;
      if (isLeavingPage) {
        isRequestingMicrophone = false;
        releaseMicrophone(stream);
        return;
      }
      clearAudioPreview();
      const recorder = new MediaRecorder(stream);
      const chunks = [];
      mediaRecorder = recorder;
      recorder.addEventListener("dataavailable", (event) => {
        if (event.data && event.data.size > 0) chunks.push(event.data);
      });
      recorder.addEventListener("stop", () => {
        if (mediaRecorder === recorder) stopElapsedTimer();
        releaseMicrophone(stream);
        if (isLeavingPage || mediaRecorder !== recorder) return;
        if (!chunks.length) {
          setRecordingStatus("No audio data was captured. You can try recording again.", "idle");
          return;
        }
        const mimeType = recorder.mimeType || chunks[0].type || "audio/webm";
        const blob = new Blob(chunks, { type: mimeType });
        const extension = mimeType.includes("ogg") ? "ogg" : mimeType.includes("mp4") ? "m4a" : mimeType.includes("wav") ? "wav" : "webm";
        showAudioPreview(blob, `voice-report.${extension}`, "Recording ready to play");
      });
      recorder.start();
      isRequestingMicrophone = false;
      startElapsedTimer();
      setRecordingStatus("Recording. Pauses will not stop the recording.", "recording");
      document.getElementById("audio-support-note").textContent = "Audio stays in browser memory. Select Stop Recording when you are finished.";
    } catch (error) {
      isRequestingMicrophone = false;
      releaseMicrophone();
      setRecordingStatus(error.name === "NotAllowedError" || error.name === "SecurityError"
        ? "Microphone permission was denied. Allow microphone access or use manual reporting."
        : error.name === "NotFoundError"
          ? "No microphone was found. Connect a microphone or use manual reporting."
          : error.name === "NotReadableError"
            ? "The microphone is busy or unavailable. Close other recording apps and try again."
            : `Could not start recording (${error.name}). You can use speech input or manual reporting.`,
      "idle");
    }
  }

  function stopRecording() {
    if (!mediaRecorder || mediaRecorder.state !== "recording") return;
    setRecordingStatus("Stopping recording and preparing audio…", "stopping");
    try {
      mediaRecorder.stop();
    } catch (error) {
      if (error.name !== "InvalidStateError") throw error;
    }
    stopElapsedTimer();
  }

  startRecordingButton.addEventListener("click", startRecording);
  stopRecordingButton.addEventListener("click", stopRecording);
  recordAgainButton.addEventListener("click", async () => {
    if (mediaRecorder && mediaRecorder.state === "recording") stopRecording();
    clearAudioPreview();
    recordingTimer.textContent = "00:00";
    await startRecording();
  });
  document.getElementById("confirmation-record-again").addEventListener("click", async () => {
    clearAudioPreview();
    recordingTimer.textContent = "00:00";
    await startRecording();
    document.querySelector(".recorder-panel").scrollIntoView({ behavior: "smooth", block: "center" });
  });
  uploadAudioButton.addEventListener("click", () => audioFileInput.click());
  audioFileInput.addEventListener("change", () => {
    const file = audioFileInput.files && audioFileInput.files[0];
    if (!file) return;
    audioFileInput.value = "";
    if (!file.type.startsWith("audio/")) {
      setRecordingStatus("That file does not appear to be an audio file. Choose an audio format.", "idle");
      return;
    }
    if (mediaRecorder && mediaRecorder.state === "recording") {
      setRecordingStatus("Stop the current recording before selecting an audio file.", "recording");
      return;
    }
    showAudioPreview(file, file.name, "Audio file ready to play");
    document.getElementById("audio-support-note").textContent = "The selected file stays in browser memory and is not uploaded.";
  });
  playRecordingButton.addEventListener("click", async () => {
    if (!audioBlob || !playback.src) return;
    try {
      await playback.play();
    } catch (error) {
      setRecordingStatus(`Playback could not start (${error.name}). Use the audio player's play control instead.`, "ready");
    }
  });
  playback.addEventListener("error", () => {
    setRecordingStatus("This browser could not play the selected audio format. You may still continue with the report.", "ready");
  });

  function renderConfirmation() {
    confirmationAnswers.replaceChildren();
    questions.forEach((question, index) => {
      const item = document.createElement("article");
      item.className = "confirmation-answer";
      const content = document.createElement("div");
      const label = document.createElement("strong");
      label.textContent = `${index + 1}. ${question}`;
      const answer = document.createElement("p");
      const value = answers[index].trim();
      answer.textContent = value || "Not provided";
      if (!value) answer.className = "not-provided";
      content.append(label, answer);
      const editButton = document.createElement("button");
      editButton.className = "edit-one-answer";
      editButton.type = "button";
      editButton.textContent = "Edit";
      editButton.setAttribute("aria-label", `Edit answer ${index + 1}`);
      editButton.addEventListener("click", () => editAnswer(index));
      item.append(content, editButton);
      confirmationAnswers.append(item);
    });

    confirmationAudio.replaceChildren();
    const audioNote = document.createElement("span");
    audioNote.className = "audio-attached";
    if (audioBlob) {
      audioNote.textContent = `Audio attached: ${audioFileName.textContent}`;
    } else {
      audioNote.textContent = "No audio attached";
    }
    confirmationAudio.append(audioNote);
  }

  function showConfirmation() {
    if (recognition) stopSpeechRecognition("Listening stopped. Your captured text is preserved.");
    renderConfirmation();
    assistantPanel.hidden = true;
    confirmationPanel.hidden = false;
    const recordingIsActive = recordingState === "recording" || recordingState === "requesting" || recordingState === "stopping";
    confirmSubmitButton.disabled = recordingIsActive;
    confirmRecordingNote.hidden = !recordingIsActive;
    document.getElementById("manual-report-details").open = false;
    confirmationPanel.scrollIntoView({ behavior: "smooth", block: "start" });
  }

  function editAnswer(index) {
    currentQuestion = index;
    confirmationPanel.hidden = true;
    assistantPanel.hidden = false;
    renderQuestion();
    assistantPanel.scrollIntoView({ behavior: "smooth", block: "start" });
    assistantAnswer.focus({ preventScroll: true });
  }

  document.getElementById("edit-answers").addEventListener("click", () => editAnswer(0));

  manualForm.addEventListener("submit", (event) => {
    event.preventDefault();
    if (recognition) stopSpeechRecognition("Listening stopped. Your captured text is preserved.");
    const manualData = new FormData(manualForm);
    answers[0] = String(manualData.get("medicine") || "").trim();
    answers[1] = String(manualData.get("problem") || "").trim();
    answers[2] = String(manualData.get("start") || "").trim();
    answers[3] = String(manualData.get("duration") || "").trim();
    currentQuestion = 0;
    showConfirmation();
  });

  confirmSubmitButton.addEventListener("click", async () => {
    if (recordingState === "recording" || recordingState === "requesting" || recordingState === "stopping") return;
    const medicineName = answers[0].trim();
    const reportedSymptoms = answers[1].trim();
    if (!medicineName || !reportedSymptoms) {
      speechStatus.textContent = "Medicine and reaction details are required to save a report. Edit the answers and provide both.";
      return;
    }
    if (!voiceMetadataForm.reportValidity()) return;

    confirmSubmitButton.disabled = true;
    confirmSubmitButton.textContent = "Saving…";
    document.getElementById("submission-status").textContent = "Saving the synthetic report to the backend…";
    const description = [
      `Reported problem: ${reportedSymptoms}`,
      answers[2].trim() ? `When it started: ${answers[2].trim()}` : "",
      answers[3].trim() ? `How long it continued: ${answers[3].trim()}` : "",
    ].filter(Boolean).join(". ");
    try {
      const report = await window.PharmaShieldApi.createReport({
        patientAge: Number(document.getElementById("voice-patient-age").value),
        gender: document.getElementById("voice-patient-gender").value,
        medicineName,
        dosage: document.getElementById("voice-dosage").value.trim(),
        reactionDate: reactionDateInput.value,
        reportedSymptoms,
        description,
      });

      const row = document.createElement("div");
      row.className = "session-report-row";
      const id = document.createElement("strong");
      id.textContent = report.id;
      const summary = document.createElement("span");
      summary.textContent = `Saved · ${report.priority || "LOW"} priority · ${report.reviewStatus} review status · Audio was not uploaded`;
      row.append(id, summary);
      sessionReportList.prepend(row);
      document.getElementById("submission-status").textContent = report.priority === "HIGH"
        ? `Report ${report.id} was saved with a HIGH safety warning. Prompt qualified human assessment is required. Audio was not uploaded.`
        : `Report ${report.id} was saved by the backend with ${report.reviewStatus} review status. Audio remains local and was not uploaded.`;
      submittedReportsPanel.hidden = false;
      confirmationPanel.hidden = true;
      document.getElementById("new-voice-report").focus({ preventScroll: true });
    } catch (error) {
      document.getElementById("submission-status").textContent = error.message;
      speechStatus.textContent = error.message;
    } finally {
      confirmSubmitButton.disabled = false;
      confirmSubmitButton.innerHTML = 'Confirm and Submit <span aria-hidden="true">→</span>';
    }
  });

  document.getElementById("new-voice-report").addEventListener("click", () => {
    answers.fill("");
    currentQuestion = 0;
    manualForm.reset();
    voiceMetadataForm.reset();
    clearAudioPreview();
    recordingTimer.textContent = "00:00";
    submittedReportsPanel.hidden = true;
    confirmationPanel.hidden = true;
    assistantPanel.hidden = false;
    confirmSubmitButton.disabled = false;
    document.getElementById("manual-report-details").open = false;
    renderQuestion();
    assistantPanel.scrollIntoView({ behavior: "smooth", block: "start" });
    assistantAnswer.focus({ preventScroll: true });
  });

  document.getElementById("voice-notifications").addEventListener("click", () => {
    speechStatus.textContent = "Notifications are not connected in this frontend demonstration.";
  });
  document.getElementById("voice-profile").addEventListener("click", async () => {
    try {
      const user = await window.PharmaShieldApi.getCurrentUser();
      speechStatus.textContent = `Signed in as ${user.fullName} (${user.role.replaceAll("_", " ")}).`;
    } catch (error) {
      speechStatus.textContent = error.message;
    }
  });

  function cleanupOnLeave() {
    isLeavingPage = true;
    window.clearInterval(recordingTimerId);
    recordingTimerId = null;
    if (recognition) {
      const activeRecognition = recognition;
      recognition = null;
      activeRecognition.onend = null;
      try {
        activeRecognition.abort();
      } catch (error) {
        if (error.name !== "InvalidStateError") throw error;
      }
    }
    if (mediaRecorder && mediaRecorder.state === "recording") {
      try {
        mediaRecorder.stop();
      } catch (error) {
        if (error.name !== "InvalidStateError") throw error;
      }
    }
    releaseMicrophone();
    if (audioObjectUrl) {
      URL.revokeObjectURL(audioObjectUrl);
      audioObjectUrl = null;
    }
    if ("speechSynthesis" in window) window.speechSynthesis.cancel();
  }

  window.addEventListener("pagehide", cleanupOnLeave);
  window.addEventListener("beforeunload", cleanupOnLeave);

  if (!("SpeechRecognition" in window) && !("webkitSpeechRecognition" in window)) {
    speechStatus.textContent = "Speech recognition is not available here. Type answers or open the manual reporting form.";
  }
  if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia || !window.MediaRecorder) {
    document.getElementById("audio-support-note").textContent = "Audio recording is not supported here. Use speech input or the manual reporting form.";
    setRecordingStatus("Audio recording is not supported in this browser.", "idle");
    startRecordingButton.disabled = true;
  }
  renderQuestion();
});
