# Um sistema de som só da prova, para ser lido com "source": PipeWire próprio, SEM aparelho nenhum de verdade. Os programas abertos depois daqui não têm como ouvir o quarto nem tocar nele:
# o microfone (voz_mic) e a caixa (voz_caixa) são virtuais, e são os únicos que existem. Mandar só o destino pelo nome não basta: quando o PipeWire não acha o nome, ele liga no microfone de verdade (aconteceu em 31/12/2026).
# Precisa de $T (pasta da prova). Deixa em $ajudas o que tem de ser fechado no fim, e som_isolado diz se está certo.
export PIPEWIRE_RUNTIME_DIR="$T/som"; mkdir -p "$T/som" "$T/som-casa"; chmod 700 "$T/som"; ajudas="${ajudas:-}"; unset PIPEWIRE_NODE PULSE_SINK PULSE_SERVER
( export XDG_STATE_HOME="$T/som-casa" XDG_CONFIG_HOME="$T/som-casa"; exec pipewire ) >"$T/som/pipewire.log" 2>&1 & ajudas="$ajudas $!"
for _ in $(seq 50); do [ -S "$T/som/pipewire-0" ] && break; sleep .1; done
( export XDG_STATE_HOME="$T/som-casa" XDG_CONFIG_HOME="$T/som-casa"; exec wireplumber -p policy ) >"$T/som/wireplumber.log" 2>&1 & ajudas="$ajudas $!" # policy: liga os programas entre si, sem procurar placa de som
sleep 1
pw-loopback -n voz-mic --capture-props='media.class=Audio/Sink node.name=voz_mic_entrada audio.position=[MONO] priority.session=1' --playback-props='media.class=Audio/Source node.name=voz_mic audio.position=[MONO] priority.session=2000' >/dev/null 2>&1 & ajudas="$ajudas $!"
pw-loopback -n voz-caixa --capture-props='media.class=Audio/Sink node.name=voz_caixa audio.position=[MONO] priority.session=2000' --playback-props='media.class=Audio/Source node.name=voz_caixa_ouvida audio.position=[MONO] priority.session=1' >/dev/null 2>&1 & ajudas="$ajudas $!"
printf 'pcm.!default { type plug slave.pcm "pipewire" }\nctl.!default { type pipewire }\n' > "$T/som/alsa.conf"; export ALSA_CONFIG_PATH="/usr/share/alsa/alsa.conf:$T/som/alsa.conf"
sleep 1.5
pw-metadata 0 default.configured.audio.source '{"name":"voz_mic"}' >/dev/null; pw-metadata 0 default.configured.audio.sink '{"name":"voz_caixa"}' >/dev/null; sleep .5
som_isolado() { local l; l=$(pw-link -io 2>/dev/null); grep -q '^voz_mic:' <<<"$l" && grep -q '^voz_caixa:' <<<"$l" && ! grep -qE '^(alsa_(input|output)\.|bluez)' <<<"$l"; }
