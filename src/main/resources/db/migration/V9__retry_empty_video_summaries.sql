-- Reasoning-Modelle lieferten bei knappem max_tokens keinen Text. Der Client gibt ihnen jetzt Reserve;
-- Videos, die daran gescheitert sind, bekommen ihre Versuche zurück und werden neu zusammengefasst.
update video_transcript
set summary_attempts = 0,
    summary_error    = null
where summary is null
  and summary_error like '%enthält keinen Text%';
