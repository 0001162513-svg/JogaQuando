(() => {
  'use strict';

  const $ = (selector, root = document) => root.querySelector(selector);
  const $$ = (selector, root = document) => Array.from(root.querySelectorAll(selector));
  const safeStorage = (storage, method, key, value) => {
    try {
      if (method === 'get') return storage.getItem(key);
      if (method === 'set') storage.setItem(key, value);
      if (method === 'remove') storage.removeItem(key);
    } catch (_) { /* O sistema continua utilizável se o navegador bloquear o armazenamento. */ }
    return null;
  };
  const getStorage = name => { try { return window[name]; } catch (_) { return null; } };
  const localStore = getStorage('localStorage');
  const sessionStore = getStorage('sessionStorage');

  // Por padrão, acompanha o tema do sistema operacional. Uma escolha manual
  // substitui essa preferência somente durante a sessão atual do navegador.
  const themeKey = 'jogaquando_theme';
  const themePreference = window.matchMedia ? window.matchMedia('(prefers-color-scheme: light)') : null;
  const savedTheme = safeStorage(sessionStore, 'get', themeKey);
  let manualTheme = savedTheme === 'light' || savedTheme === 'dark' ? savedTheme : null;
  const systemTheme = () => themePreference && themePreference.matches ? 'light' : 'dark';
  const applyTheme = theme => {
    const light = theme === 'light';
    document.documentElement.classList.toggle('light', light);
    document.body.classList.toggle('light', light);
    document.documentElement.style.colorScheme = light ? 'light' : 'dark';
    $$('.theme-toggle').forEach(button => {
      button.setAttribute('aria-pressed', String(light));
      button.setAttribute('title', light ? 'Mudar para tema escuro' : 'Mudar para tema claro');
      button.setAttribute('aria-label', light ? 'Mudar para tema escuro' : 'Mudar para tema claro');
      button.textContent = light ? '☾' : '☼';
    });
  };
  applyTheme(manualTheme || systemTheme());
  if (themePreference && typeof themePreference.addEventListener === 'function') {
    themePreference.addEventListener('change', () => {
      if (!manualTheme) applyTheme(systemTheme());
    });
  }
  $$('.theme-toggle').forEach(button => {
    button.addEventListener('click', () => {
      const nextTheme = document.body.classList.contains('light') ? 'dark' : 'light';
      manualTheme = nextTheme;
      safeStorage(sessionStore, 'set', themeKey, nextTheme);
      applyTheme(nextTheme);
    });
  });

  // A régua leva suavemente ao lançamento e destaca o card, sem alterar a URL.
  document.addEventListener('click', event => {
    const marker = event.target.closest('.ruler-days a.day-game-marker[data-jump-target]');
    if (!marker) return;
    const target = document.getElementById(marker.dataset.jumpTarget || '');
    if (!target) return;
    event.preventDefault();
    target.scrollIntoView({ behavior: 'smooth', block: 'center' });
    target.classList.add('flash');
    window.setTimeout(() => target.classList.remove('flash'), 1600);
  });


  // Cada jogo possui seu próprio marcador na régua. A prévia usa posição fixa
  // para não ser cortada pela rolagem horizontal do mês.
  const dayGameMarkers = $$('[data-day-game-marker]');
  const positionDayGamePreview = marker => {
    const preview = $('.day-game-preview', marker);
    if (!preview) return;
    preview.classList.add('is-visible');
    const markerRect = marker.getBoundingClientRect();
    const previewRect = preview.getBoundingClientRect();
    const margin = 12;
    const left = Math.max(margin, Math.min(
      window.innerWidth - previewRect.width - margin,
      markerRect.left + markerRect.width / 2 - previewRect.width / 2
    ));
    let top = markerRect.top - previewRect.height - 10;
    if (top < margin) top = Math.min(window.innerHeight - previewRect.height - margin, markerRect.bottom + 10);
    preview.style.left = `${left}px`;
    preview.style.top = `${Math.max(margin, top)}px`;
  };
  dayGameMarkers.forEach(marker => {
    marker.addEventListener('mouseenter', () => positionDayGamePreview(marker));
    marker.addEventListener('focus', () => positionDayGamePreview(marker));
    marker.addEventListener('mouseleave', () => $('.day-game-preview', marker)?.classList.remove('is-visible'));
    marker.addEventListener('blur', () => $('.day-game-preview', marker)?.classList.remove('is-visible'));
  });
  window.addEventListener('resize', () => dayGameMarkers.forEach(marker => {
    if ($('.day-game-preview.is-visible', marker)) positionDayGamePreview(marker);
  }));
  window.addEventListener('scroll', () => dayGameMarkers.forEach(marker => {
    $('.day-game-preview', marker)?.classList.remove('is-visible');
  }), { passive: true });
  const rulerDays = $('.ruler-days');
  if (rulerDays) rulerDays.addEventListener('scroll', () => {
    dayGameMarkers.forEach(marker => $('.day-game-preview', marker)?.classList.remove('is-visible'));
  }, { passive: true });

  // Contas com e-mail pendente podem navegar e consultar o conteúdo,
  // mas não podem executar ações sociais. O servidor aplica a mesma regra.
  const pageHeader = $('header.bar[data-email-verificado]');
  const emailPending = Boolean(pageHeader && pageHeader.dataset.emailVerificado === 'false');
  if (emailPending) {
    const main = $('.main');
    if (main && !$('.email-readonly-note', main)) {
      const note = document.createElement('div');
      note.className = 'email-readonly-note';
      note.setAttribute('role', 'status');
      const message = document.createElement('span');
      message.textContent = 'Você pode navegar e consultar a plataforma. Para seguir jogos, curtir, comentar ou publicar, confirme seu e-mail em ';
      const link = document.createElement('a');
      link.href = '/perfil#confirmar-email';
      link.textContent = 'Meu perfil';
      note.append(message, link);
      main.insertBefore(note, main.firstChild);
    }

    const socialAction = /\/(?:seguir|reacao)(?:\/|$)|\/publicacoes(?:\/|$)|\/comentarios(?:\/|$)/;
    $$('form[action]').forEach(form => {
      const action = form.getAttribute('action') || '';
      if (!socialAction.test(action)) return;
      form.classList.add('email-verification-locked');
      form.dataset.emailVerificationLocked = 'true';
      $$('button[type="submit"], input[type="submit"], textarea, input[type="file"], select', form).forEach(control => {
        control.disabled = true;
        control.title = 'Confirme seu e-mail em Meu perfil para usar esta função.';
        control.setAttribute('aria-disabled', 'true');
      });
    });

    $$('a[href*="/publicacoes/"][href$="/editar"]').forEach(link => {
      link.setAttribute('aria-disabled', 'true');
      link.setAttribute('title', 'Confirme seu e-mail em Meu perfil para editar publicações.');
      link.addEventListener('click', event => event.preventDefault());
      link.classList.add('email-verification-locked-link');
    });
  }

  // Menu desktop amplo e drawer lateral no mobile/tablet.
  const navToggle = $('.nav-toggle');
  const mainNav = $('#mainNav');
  const navBackdrop = $('#navBackdrop');
  const navClose = $('.nav-close');
  const mobileNavigation = window.matchMedia('(max-width: 1179.98px)');
  const setNavigationOpen = (open, restoreFocus = false) => {
    if (!navToggle || !mainNav) return;
    const shouldOpen = Boolean(open && mobileNavigation.matches);
    mainNav.classList.toggle('open', shouldOpen);
    mainNav.setAttribute('aria-hidden', String(!shouldOpen && mobileNavigation.matches));
    navToggle.setAttribute('aria-expanded', String(shouldOpen));
    navToggle.setAttribute('aria-label', shouldOpen ? 'Fechar menu' : 'Abrir menu');
    document.body.classList.toggle('nav-drawer-open', shouldOpen);
    if (navBackdrop) navBackdrop.hidden = !shouldOpen;
    if (shouldOpen) {
      const firstLink = $('a', mainNav);
      if (firstLink) firstLink.focus({ preventScroll: true });
    } else if (restoreFocus) {
      navToggle.focus({ preventScroll: true });
    }
  };
  if (navToggle && mainNav) {
    navToggle.addEventListener('click', () => setNavigationOpen(!mainNav.classList.contains('open')));
    navClose?.addEventListener('click', () => setNavigationOpen(false, true));
    navBackdrop?.addEventListener('click', () => setNavigationOpen(false, true));
    mainNav.addEventListener('click', event => {
      if (event.target.closest('a')) setNavigationOpen(false);
    });
    document.addEventListener('keydown', event => {
      if (event.key === 'Escape' && mainNav.classList.contains('open')) setNavigationOpen(false, true);
    });
    const syncNavigationMode = () => {
      if (!mobileNavigation.matches) setNavigationOpen(false);
      else mainNav.setAttribute('aria-hidden', 'true');
    };
    if (typeof mobileNavigation.addEventListener === 'function') {
      mobileNavigation.addEventListener('change', syncNavigationMode);
    }
    syncNavigationMode();
  }

  // Máscaras de documento e campos empresariais opcionais para cadastro indie.
  const cpf = $('#cpf');
  const cnpj = $('#cnpj');
  const indie = $('#souDesenvolvedorIndie');
  const companyFields = $('#companyFields');
  const companyInputs = ['distribuidora', 'cnpj', 'emailEmpresarial'].map(id => $('#' + id)).filter(Boolean);
  const registrationType = $('#tipo');
  const responsibleFields = $('#responsibleFields');
  function updateRegistrationType() {
    if (!registrationType || !responsibleFields) return;
    const isResponsible = registrationType.value === 'responsavel';
    responsibleFields.hidden = !isResponsible;
    responsibleFields.classList.toggle('hidden', !isResponsible);
    if (!isResponsible && indie) indie.checked = true;
    updateCompanyFields();
  }
  const maskCpf = value => {
    const digits = String(value || '').replace(/\D/g, '').slice(0, 11);
    return digits.replace(/(\d{3})(\d)/, '$1.$2').replace(/(\d{3})(\d)/, '$1.$2').replace(/(\d{3})(\d{1,2})$/, '$1-$2');
  };
  const maskCnpj = value => {
    const raw = String(value || '').toUpperCase().replace(/[^A-Z0-9]/g, '').slice(0, 14);
    let result = '';
    for (let i = 0; i < raw.length; i++) {
      if (i === 2 || i === 5) result += '.';
      if (i === 8) result += '/';
      if (i === 12) result += '-';
      result += raw[i];
    }
    return result;
  };
  if (cpf) cpf.addEventListener('input', () => { cpf.value = maskCpf(cpf.value); });
  if (cnpj) cnpj.addEventListener('input', () => { cnpj.value = maskCnpj(cnpj.value); });
  const birthDateText = $('#dataNascimentoTexto');
  if (birthDateText) birthDateText.addEventListener('input', () => {
    const digits = birthDateText.value.replace(/\D/g, '').slice(0, 8);
    birthDateText.value = digits.length > 4 ? digits.replace(/(\d{2})(\d{2})(\d{1,4})/, '$1/$2/$3')
      : digits.length > 2 ? digits.replace(/(\d{2})(\d{1,2})/, '$1/$2') : digits;
  });
  function updateCompanyFields() {
    if (!indie || !companyFields) return;
    const show = !indie.checked;
    companyFields.hidden = !show;
    companyFields.classList.toggle('hidden', !show);
    companyInputs.forEach(input => {
      input.required = show;
      input.disabled = !show;
    });
  }
  if (indie) indie.addEventListener('change', updateCompanyFields);
  if (registrationType) registrationType.addEventListener('change', updateRegistrationType);
  if (registrationType && responsibleFields) updateRegistrationType();
  else if (indie) updateCompanyFields();

  // Validações no navegador espelham as regras de cadastro do Java.
  // O servidor continua sendo a validação definitiva.
  const normalizeCpf = value => String(value || '').replace(/\D/g, '');
  const normalizeCnpj = value => String(value || '').toUpperCase().replace(/[^A-Z0-9]/g, '');
  const allSameCharacters = value => value.length > 0 && new Set(value).size === 1;
  const validEmailFormat = value => {
    const email = String(value || '').trim();
    if (email.length > 254) return false;
    const parts = email.split('@');
    if (parts.length !== 2) return false;
    const [local, domain] = parts;
    if (!local || local.length > 64 || domain.length > 253 || local.startsWith('.') || local.endsWith('.') || local.includes('..')) return false;
    const atom = "[A-Za-z0-9!#$%&'*+/=?^_`{|}~-]+";
    if (!new RegExp(`^${atom}(?:\\.${atom})*$`).test(local)) return false;
    const labels = domain.split('.');
    if (labels.length < 2 || labels.some(label => !label || label.length > 63 || !/^[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?$/.test(label))) return false;
    return /^[A-Za-z]{2,63}$/.test(labels.at(-1));
  };
  const validFullName = value => {
    const name = String(value || '').trim().replace(/\s+/g, ' ');
    return name.length >= 5 && name.length <= 150 && /^\p{L}+(?:[ '-]\p{L}+)+$/u.test(name);
  };
  const validNicknameFormat = value => {
    const nick = String(value || '').trim();
    return nick.length >= 3 && nick.length <= 40 && /^[\p{L}\p{N}]+(?:[._-][\p{L}\p{N}]+)*$/u.test(nick);
  };
  const validCpf = value => {
    const raw = String(value || '').trim();
    if (!/^\d{11}$|^\d{3}\.\d{3}\.\d{3}-\d{2}$/.test(raw)) return false;
    const cpfValue = normalizeCpf(raw);
    if (!/^\d{11}$/.test(cpfValue) || allSameCharacters(cpfValue)) return false;
    const calculate = (base, weight) => {
      let sum = 0;
      for (let i = 0; i < base.length; i++) sum += Number(base[i]) * (weight - i);
      const remainder = sum % 11;
      return remainder < 2 ? 0 : 11 - remainder;
    };
    const first = calculate(cpfValue.slice(0, 9), 10);
    const second = calculate(cpfValue.slice(0, 9) + first, 11);
    return Number(cpfValue[9]) === first && Number(cpfValue[10]) === second;
  };
  const validCnpj = value => {
    const raw = String(value || '').trim().toUpperCase();
    if (!/^[A-Z0-9]{12}\d{2}$|^[A-Z0-9]{2}\.[A-Z0-9]{3}\.[A-Z0-9]{3}\/[A-Z0-9]{4}-\d{2}$/.test(raw)) return false;
    const cnpjValue = normalizeCnpj(raw);
    if (!/^[A-Z0-9]{12}\d{2}$/.test(cnpjValue) || allSameCharacters(cnpjValue)) return false;
    const calculate = (base, weights) => {
      let sum = 0;
      for (let i = 0; i < weights.length; i++) sum += (base.charCodeAt(i) - 48) * weights[i];
      const remainder = sum % 11;
      return remainder < 2 ? 0 : 11 - remainder;
    };
    const first = calculate(cnpjValue.slice(0, 12), [5,4,3,2,9,8,7,6,5,4,3,2]);
    const second = calculate(cnpjValue.slice(0, 12) + first, [6,5,4,3,2,9,8,7,6,5,4,3,2]);
    return Number(cnpjValue[12]) === first && Number(cnpjValue[13]) === second;
  };
  const recoveryForm = $('form[data-recovery-form]');
  if (recoveryForm) {
    const keyStep = $('#recoveryKeyStep', recoveryForm);
    const passwordStep = $('#recoveryPasswordStep', recoveryForm);
    const passwordFields = [$('#novaSenha', recoveryForm), $('#confirmacaoSenha', recoveryForm)].filter(Boolean);
    $('#recoveryContinue', recoveryForm)?.addEventListener('click', () => {
      const email = $('#email', recoveryForm);
      const key = $('#chaveRecuperacao', recoveryForm);
      if (!email?.value.trim() || !validEmailFormat(email.value)) {
        email?.setCustomValidity('Informe um e-mail em formato válido.');
        email?.reportValidity();
        return;
      }
      email.setCustomValidity('');
      if (!key?.value.trim()) {
        key?.setCustomValidity('Informe sua chave de recuperação.');
        key?.reportValidity();
        return;
      }
      key.setCustomValidity('');
      keyStep.hidden = true;
      passwordStep.hidden = false;
      passwordFields.forEach(input => { input.disabled = false; });
      passwordFields[0]?.focus();
    });
    $('#recoveryBack', recoveryForm)?.addEventListener('click', () => {
      passwordStep.hidden = true;
      keyStep.hidden = false;
      passwordFields.forEach(input => { input.disabled = true; });
    });
    recoveryForm.addEventListener('input', event => {
      if (event.target instanceof HTMLInputElement) event.target.setCustomValidity('');
    });
    recoveryForm.addEventListener('submit', event => {
      const password = $('#novaSenha', recoveryForm);
      const confirmation = $('#confirmacaoSenha', recoveryForm);
      const validPassword = password && password.value.length >= 8 && /[A-Z]/.test(password.value) && /[^A-Za-z0-9]/.test(password.value);
      if (!validPassword) {
        event.preventDefault();
        password.setCustomValidity('A nova senha precisa ter ao menos 8 caracteres, uma maiúscula e um caractere especial.');
        password.reportValidity();
        return;
      }
      if (password.value !== confirmation.value) {
        event.preventDefault();
        confirmation.setCustomValidity('A confirmação da senha não corresponde.');
        confirmation.reportValidity();
      }
    });
  }

  const recoveryEmailRequestForm = $('form[data-recovery-email-request]');
  if (recoveryEmailRequestForm) {
    recoveryEmailRequestForm.addEventListener('input', event => {
      if (event.target instanceof HTMLInputElement) event.target.setCustomValidity('');
    });
    recoveryEmailRequestForm.addEventListener('submit', event => {
      const email = $('#emailSolicitacao', recoveryEmailRequestForm);
      if (!email?.value.trim() || !validEmailFormat(email.value)) {
        event.preventDefault();
        email?.setCustomValidity('Informe um e-mail em formato válido.');
        email?.reportValidity();
      }
    });
  }

  const recoveryTokenForm = $('form[data-recovery-token-form]');
  if (recoveryTokenForm) {
    recoveryTokenForm.addEventListener('input', event => {
      if (event.target instanceof HTMLInputElement) event.target.setCustomValidity('');
    });
    recoveryTokenForm.addEventListener('submit', event => {
      const token = $('#tokenRecuperacao', recoveryTokenForm);
      const password = $('#tokenNovaSenha', recoveryTokenForm);
      const confirmation = $('#tokenConfirmacaoSenha', recoveryTokenForm);
      if (!token?.value.trim()) {
        event.preventDefault();
        token?.setCustomValidity('Informe o token recebido por e-mail.');
        token?.reportValidity();
        return;
      }
      const validPassword = password && password.value.length >= 8
          && /[A-Z]/.test(password.value) && /[^A-Za-z0-9]/.test(password.value);
      if (!validPassword) {
        event.preventDefault();
        password.setCustomValidity('A nova senha precisa ter ao menos 8 caracteres, uma maiúscula e um caractere especial.');
        password.reportValidity();
        return;
      }
      if (password.value !== confirmation.value) {
        event.preventDefault();
        confirmation.setCustomValidity('A confirmação da nova senha não corresponde.');
        confirmation.reportValidity();
      }
    });
  }

  const signupForm = $('form[data-signup-form]');
  if (signupForm) {
    signupForm.addEventListener('input', event => {
      if (event.target instanceof HTMLInputElement || event.target instanceof HTMLTextAreaElement) event.target.setCustomValidity('');
    });
    signupForm.addEventListener('submit', event => {
      const field = id => $('#' + id, signupForm);
      const checks = [
        [field('nome'), validFullName(field('nome')?.value), 'Informe um nome completo válido, com nome e sobrenome.'],
        [field('nickName'), validNicknameFormat(field('nickName')?.value), 'O nome de usuário deve ter de 3 a 40 caracteres: letras, números, ponto, hífen ou sublinhado.'],
        [field('email'), validEmailFormat(field('email')?.value), 'Informe um e-mail em formato válido, como voce@email.com.'],
        [field('cpf'), validCpf(field('cpf')?.value), 'CPF inválido. Confira o formato e os 11 dígitos verificadores.'],
        [field('senha'), Boolean(field('senha')?.value && field('senha').value.length >= 8 && /[A-Z]/.test(field('senha').value) && /[^A-Za-z0-9]/.test(field('senha').value)), 'A senha precisa ter ao menos 8 caracteres, uma maiúscula e um caractere especial.'],
        [field('confirmacaoSenha'), field('senha')?.value === field('confirmacaoSenha')?.value, 'A confirmação da senha não corresponde.']
      ];
      const birth = field('dataNascimentoTexto');
      const birthIso = field('dataNascimento');
      if (birth && birth.value) {
        const match = /^(\d{2})\/(\d{2})\/(\d{4})$/.exec(birth.value.trim());
        let iso = null;
        if (match) {
          const day = Number(match[1]), month = Number(match[2]), year = Number(match[3]);
          const date = new Date(Date.UTC(year, month - 1, day));
          if (date.getUTCFullYear() === year && date.getUTCMonth() === month - 1 && date.getUTCDate() === day) {
            iso = `${match[3]}-${match[2]}-${match[1]}`;
          }
        }
        const min = signupForm.dataset.minBirth || '';
        const max = signupForm.dataset.maxBirth || '';
        const validAge = Boolean(iso && (!min || iso >= min) && (!max || iso <= max));
        checks.push([birth, validAge, 'Informe uma data de nascimento válida para concluir o cadastro.']);
        if (birthIso) birthIso.value = validAge ? iso : '';
      }
      if (indie && !indie.checked) {
        checks.push([field('cnpj'), validCnpj(field('cnpj')?.value), 'CNPJ inválido. O formato aceita letras e números nas 12 primeiras posições e 2 dígitos verificadores.']);
        checks.push([field('emailEmpresarial'), validEmailFormat(field('emailEmpresarial')?.value), 'Informe um e-mail empresarial em formato válido.']);
      } else {
        if (field('cnpj')?.value.trim()) checks.push([field('cnpj'), validCnpj(field('cnpj').value), 'CNPJ inválido. Confira as 12 primeiras posições e os 2 dígitos verificadores.']);
        if (field('emailEmpresarial')?.value.trim()) checks.push([field('emailEmpresarial'), validEmailFormat(field('emailEmpresarial').value), 'Informe um e-mail empresarial em formato válido.']);
      }
      for (const [input, valid, message] of checks) {
        if (!input) continue;
        input.setCustomValidity(valid ? '' : message);
      }
      const firstInvalid = checks.map(check => check[0]).find(input => input && !input.checkValidity());
      if (firstInvalid) {
        event.preventDefault();
        firstInvalid.reportValidity();
      }
    });
  }
  const loginForm = $('form[data-login-form]');
  if (loginForm) loginForm.addEventListener('submit', event => {
    const email = $('#email', loginForm);
    if (email && !validEmailFormat(email.value)) {
      event.preventDefault();
      email.setCustomValidity('Informe um e-mail em formato válido, como voce@email.com.');
      email.reportValidity();
    } else if (email) email.setCustomValidity('');
  });
  $$('input[type="email"]').forEach(email => email.addEventListener('input', () => email.setCustomValidity('')));
  $$('input[name="senha"], input[name="confirmacaoSenha"]').forEach(input => input.addEventListener('input', () => input.setCustomValidity('')));

  // Cada switch envia apenas sua própria preferência, evitando sobrescrever as outras.
  $$('.preference-form').forEach(form => {
    const toggle = $('[data-pref-toggle]', form);
    const value = $('input[type="hidden"]', form);
    if (!toggle || !value) return;
    toggle.addEventListener('change', () => {
      value.value = String(toggle.checked);
      form.requestSubmit();
    });
  });
  $$('[data-notification-toggle]').forEach(button => {
    button.addEventListener('click', () => {
      const form = button.closest('.preference-form');
      const toggle = form && $('[data-pref-toggle]', form);
      if (!form || !toggle) return;
      toggle.checked = !toggle.checked;
      toggle.dispatchEvent(new Event('change', { bubbles: true }));
    });
  });

  // Prévia e validação da imagem de perfil, sem enviar o arquivo ao servidor ainda.
  const photoInput = $('#arquivo');
  if (photoInput) {
    photoInput.addEventListener('change', () => {
      const image = $('.profile-identity .avatar img');
      const file = photoInput.files && photoInput.files[0];
      if (!file) return;
      const extension = (file.name.split('.').pop() || '').toLowerCase();
      if (!['jpg', 'jpeg', 'png'].includes(extension)) {
        photoInput.value = '';
        showDialog('Formato não permitido', 'Escolha uma imagem JPG ou PNG.');
        return;
      }
      if (file.size > 10 * 1024 * 1024) {
        photoInput.value = '';
        showDialog('Arquivo muito grande', 'A imagem deve ter no máximo 10 MB.');
        return;
      }
      if (!image) return;
      const reader = new FileReader();
      reader.addEventListener('load', () => { image.src = String(reader.result); });
      reader.readAsDataURL(file);
    });
  }

  function makeDialog() {
    let dialog = $('#jogaQuandoDialog');
    if (dialog) return dialog;
    dialog = document.createElement('dialog');
    dialog.id = 'jogaQuandoDialog';
    dialog.className = 'app-dialog';
    dialog.innerHTML = '<div class="modal" role="document"><div class="dialog-content"></div></div>';
    document.body.appendChild(dialog);
    dialog.addEventListener('click', event => {
      if (event.target === dialog) dialog.close();
    });
    return dialog;
  }

  function showDialog(title, message, confirmText = 'Fechar', onConfirm = null, cancelText = '') {
    const dialog = makeDialog();
    const content = $('.dialog-content', dialog);
    content.replaceChildren();
    const heading = document.createElement('h2');
    heading.textContent = title;
    const body = document.createElement('p');
    body.className = 'muted';
    body.textContent = message;
    const actions = document.createElement('div');
    actions.className = 'end';
    if (cancelText) {
      const cancel = document.createElement('button');
      cancel.type = 'button';
      cancel.className = 'btn';
      cancel.textContent = cancelText;
      cancel.addEventListener('click', () => dialog.close());
      actions.appendChild(cancel);
    }
    const accept = document.createElement('button');
    accept.type = 'button';
    accept.className = 'btn primary';
    accept.textContent = confirmText;
    accept.addEventListener('click', () => { dialog.close(); if (onConfirm) onConfirm(); });
    actions.appendChild(accept);
    content.append(heading, body, actions);
    if (!dialog.open) dialog.showModal();
    return dialog;
  }

  // Justificativa em modal temático para banimentos e remoções administrativas.
  function showReasonDialog(form) {
    const dialog = makeDialog();
    const content = $('.dialog-content', dialog);
    content.replaceChildren();
    const heading = document.createElement('h2');
    heading.textContent = `${form.dataset.actionLabel || 'Confirmar'} registro`;
    const body = document.createElement('p');
    body.className = 'muted';
    body.textContent = 'Informe a justificativa. O registro ficará no histórico temporário por dois meses antes da exclusão definitiva.';
    const label = document.createElement('label');
    label.className = 'field';
    label.textContent = 'Justificativa obrigatória';
    const reason = document.createElement('textarea');
    reason.className = 'form-control input';
    reason.rows = 4;
    reason.maxLength = 500;
    reason.required = true;
    reason.placeholder = 'Explique o motivo desta ação';
    label.appendChild(reason);
    const actions = document.createElement('div');
    actions.className = 'end';
    const cancel = document.createElement('button');
    cancel.type = 'button'; cancel.className = 'btn'; cancel.textContent = 'Cancelar';
    cancel.addEventListener('click', () => dialog.close());
    const accept = document.createElement('button');
    accept.type = 'button'; accept.className = 'btn danger'; accept.textContent = form.dataset.actionLabel || 'Confirmar';
    accept.addEventListener('click', () => {
      const value = reason.value.trim();
      if (!value) { reason.setCustomValidity('Informe a justificativa.'); reason.reportValidity(); reason.setCustomValidity(''); return; }
      const target = $('input[name="justificativa"]', form);
      if (!target) return;
      target.value = value;
      form.dataset.reasonConfirmed = 'true';
      dialog.close();
      form.requestSubmit();
    });
    actions.append(cancel, accept);
    content.append(heading, body, label, actions);
    if (!dialog.open) dialog.showModal();
    reason.focus();
  }

  // Confirmações nos envios destrutivos; justificativas administrativas ficam no mesmo modal.
  document.addEventListener('submit', event => {
    const form = event.target;
    if (!(form instanceof HTMLFormElement)) return;
    if (form.hasAttribute('data-reason-required')) {
      if (form.dataset.reasonConfirmed === 'true') { delete form.dataset.reasonConfirmed; return; }
      event.preventDefault();
      showReasonDialog(form);
      return;
    }
    if (!form.hasAttribute('data-confirm')) return;
    if (form.dataset.confirmed === 'true') {
      delete form.dataset.confirmed;
      return;
    }
    event.preventDefault();
    const prompt = form.getAttribute('data-confirm') || 'Confirma esta ação?';
    showDialog('Confirmar ação', prompt, 'Confirmar', () => {
      form.dataset.confirmed = 'true';
      form.requestSubmit();
    }, 'Cancelar');
  });

  // Avisos de moderação pendentes para Responsáveis de jogo.
  const noticeData = $('#moderationNoticeData');
  if (noticeData && noticeData.children.length) {
    const notices = Array.from(noticeData.children).map(item => ({
      name: item.dataset.name || 'Jogo',
      reason: item.dataset.reason || 'O jogo recebeu uma ação de moderação.',
      date: item.dataset.date || 'Não informada'
    }));
    const dialog = makeDialog();
    const content = $('.dialog-content', dialog);
    content.replaceChildren();
    const heading = document.createElement('h2');
    heading.textContent = notices.length === 1 ? 'Um jogo recebeu uma ação de moderação' : 'Jogos com ações de moderação';
    const intro = document.createElement('p');
    intro.className = 'muted';
    intro.textContent = 'O administrador removeu os jogos abaixo da plataforma. Confira as justificativas e confirme que tomou conhecimento.';
    const list = document.createElement('div');
    notices.forEach(item => {
      const note = document.createElement('div');
      note.className = 'modal-note';
      const name = document.createElement('strong'); name.textContent = item.name;
      const reason = document.createElement('p'); reason.textContent = item.reason;
      const date = document.createElement('span'); date.className = 'muted small'; date.textContent = `Exclusão definitiva prevista para ${item.date}.`;
      note.append(name, reason, date); list.appendChild(note);
    });
    const actions = document.createElement('div'); actions.className = 'end';
    const acknowledge = document.createElement('button'); acknowledge.type = 'button'; acknowledge.className = 'btn primary'; acknowledge.textContent = 'Entendi';
    acknowledge.addEventListener('click', () => {
      const form = $('#acknowledgeAllNotices');
      if (form) form.requestSubmit(); else dialog.close();
    });
    actions.appendChild(acknowledge);
    content.append(heading, intro, list, actions);
    dialog.showModal();
  }

  // Alertas de novas publicações dos jogos acompanhados, com a mesma periodicidade do sistema anterior.
  const userContext = $('#userUiContext');
  const badge = $('#newsBadge');
  if (userContext && badge && userContext.dataset.notificacoesAtivas === 'true') {
    const userId = userContext.dataset.userId || 'player';
    const lastSeenKey = `jogaquando_last_news_seen_${userId}`;
    const knownKey = `jogaquando_known_news_${userId}`;
    const countKey = `jogaquando_news_count_${userId}`;
    const initKey = `jogaquando_news_initialized_${userId}`;
    let known = new Set();
    let latestRows = [];
    let count = Number(safeStorage(sessionStore, 'get', countKey) || 0);
    try { known = new Set(JSON.parse(safeStorage(sessionStore, 'get', knownKey) || '[]').map(String)); }
    catch (_) { known = new Set(); }

    function updateBadge() {
      badge.textContent = count > 99 ? '99+' : String(count);
      badge.classList.toggle('hidden', count < 1);
      safeStorage(sessionStore, 'set', countKey, String(count));
    }

    function newsDialog(rows) {
      const dialog = makeDialog();
      const content = $('.dialog-content', dialog);
      content.replaceChildren();
      const heading = document.createElement('div');
      heading.className = 'news-modal-head';
      const title = document.createElement('h2');
      title.textContent = 'Novidades nos seus jogos';
      heading.appendChild(title);
      const description = document.createElement('p');
      description.textContent = `Encontramos ${rows.length} ${rows.length === 1 ? 'nova publicação' : 'novas publicações'} nos jogos que você acompanha.`;
      const entries = document.createElement('div');
      rows.slice(0, 5).forEach(row => {
        const note = document.createElement('div');
        note.className = 'modal-note';
        const postTitle = document.createElement('strong');
        postTitle.textContent = row.nome || 'Nova publicação';
        const game = document.createElement('p');
        game.textContent = row.jogoNome || 'Jogo acompanhado';
        const author = document.createElement('span');
        author.className = 'muted small';
        author.textContent = row.autorNickName || row.autorNome || 'Novo conteúdo';
        note.append(postTitle, game, author);
        entries.appendChild(note);
      });
      if (rows.length > 5) {
        const more = document.createElement('p');
        more.className = 'muted small';
        more.textContent = `E mais ${rows.length - 5} novidade(s).`;
        entries.appendChild(more);
      }
      const actions = document.createElement('div');
      actions.className = 'end';
      const later = document.createElement('button');
      later.type = 'button'; later.className = 'btn'; later.textContent = 'Ver depois';
      later.addEventListener('click', () => dialog.close());
      const openNews = document.createElement('button');
      openNews.type = 'button'; openNews.className = 'btn primary'; openNews.textContent = 'Ver Notícias';
      openNews.addEventListener('click', () => {
        const maxId = latestRows.reduce((max, row) => Math.max(max, Number(row.idpublicacao) || 0), 0);
        safeStorage(localStore, 'set', lastSeenKey, String(maxId));
        count = 0; updateBadge(); dialog.close(); window.location.href = '/noticias';
      });
      actions.append(later, openNews);
      content.append(heading, description, entries, actions);
      if (!dialog.open) dialog.showModal();
    }

    async function checkNews(announce = true) {
      try {
        const response = await fetch('/notificacoes/novas', { credentials: 'same-origin', headers: { Accept: 'application/json' } });
        if (!response.ok) return;
        const rows = await response.json();
        if (!Array.isArray(rows)) return;
        latestRows = rows;
        const currentIds = new Set(rows.map(row => String(row.idpublicacao)));
        const initialized = safeStorage(sessionStore, 'get', initKey) === '1';
        if (!initialized) {
          let lastSeen = safeStorage(localStore, 'get', lastSeenKey);
          const latestId = rows.reduce((max, row) => Math.max(max, Number(row.idpublicacao) || 0), 0);
          if (lastSeen !== null && latestId < Number(lastSeen)) lastSeen = null;
          const fresh = lastSeen === null ? rows : rows.filter(row => (Number(row.idpublicacao) || 0) > Number(lastSeen));
          known = currentIds;
          count = fresh.length;
          safeStorage(sessionStore, 'set', initKey, '1');
          safeStorage(sessionStore, 'set', knownKey, JSON.stringify(Array.from(known)));
          updateBadge();
          if (announce && fresh.length) newsDialog(fresh);
          return;
        }
        const added = rows.filter(row => !known.has(String(row.idpublicacao)));
        known = currentIds;
        safeStorage(sessionStore, 'set', knownKey, JSON.stringify(Array.from(known)));
        if (added.length) {
          count += added.length;
          updateBadge();
          if (announce) newsDialog(added);
          if (window.location.pathname === '/noticias') window.location.reload();
        } else {
          updateBadge();
        }
      } catch (_) { /* A consulta de alertas não deve bloquear a navegação. */ }
    }

    async function refreshNewsSnapshotSilently() {
      try {
        const response = await fetch('/notificacoes/novas', { credentials: 'same-origin', headers: { Accept: 'application/json' } });
        if (!response.ok) return;
        const rows = await response.json();
        if (!Array.isArray(rows)) return;
        latestRows = rows;
        known = new Set(rows.map(row => String(row.idpublicacao)));
        safeStorage(sessionStore, 'set', initKey, '1');
        safeStorage(sessionStore, 'set', knownKey, JSON.stringify(Array.from(known)));
        updateBadge();
      } catch (_) { /* A sincronização silenciosa não deve bloquear a navegação. */ }
    }

    const currentUrl = new URL(window.location.href);
    const syncNews = currentUrl.searchParams.get('syncNews') === '1';
    if (syncNews) {
      currentUrl.searchParams.delete('syncNews');
      window.history.replaceState({}, '', currentUrl.pathname + currentUrl.search + currentUrl.hash);
    }
    updateBadge();
    if (syncNews) refreshNewsSnapshotSilently();
    else checkNews(true);
    window.setInterval(() => checkNews(true), 45000);
    document.addEventListener('visibilitychange', () => {
      if (document.visibilityState === 'visible') checkNews(true);
    });
    document.addEventListener('click', event => {
      const link = event.target.closest('a[href="/noticias"], a[href^="/noticias?"]');
      if (!link) return;
      const maxId = latestRows.reduce((max, row) => Math.max(max, Number(row.idpublicacao) || 0), 0);
      safeStorage(localStore, 'set', lastSeenKey, String(maxId));
      count = 0;
      updateBadge();
    });
  } else if (badge) {
    badge.classList.add('hidden');
    const context = $('#userUiContext');
    if (context) {
      const userId = context.dataset.userId || 'player';
      safeStorage(sessionStore, 'remove', `jogaquando_news_count_${userId}`);
      safeStorage(sessionStore, 'remove', `jogaquando_known_news_${userId}`);
      safeStorage(sessionStore, 'remove', `jogaquando_news_initialized_${userId}`);
    }
  }

  // Confere se os lançamentos do mês atual mudaram no servidor.
  // A agenda só recarrega quando um jogo é incluído, removido ou muda de data/dados visíveis.
  const liveAgenda = $('[data-agenda-live]');
  if (liveAgenda) {
    let checkingAgenda = false;
    const checkAgendaChanges = async () => {
      if (checkingAgenda || document.visibilityState !== 'visible') return;
      checkingAgenda = true;
      try {
        const response = await fetch('/agenda/estado', {
          method: 'GET', credentials: 'same-origin', cache: 'no-store',
          headers: { Accept: 'application/json' }
        });
        if (response.redirected) {
          window.location.assign('/login');
          return;
        }
        if (!response.ok || !(response.headers.get('content-type') || '').includes('application/json')) return;
        const result = await response.json();
        if (result.assinatura && result.assinatura !== liveAgenda.dataset.agendaSignature) {
          window.location.reload();
        }
      } catch (_) {
        // Falhas transitórias de rede não interrompem a navegação.
      } finally {
        checkingAgenda = false;
      }
    };
    window.setInterval(checkAgendaChanges, 45000);
    document.addEventListener('visibilitychange', () => {
      if (document.visibilityState === 'visible') checkAgendaChanges();
    });
  }

  // A agenda acompanha a virada do dia e do mês no fuso de São Paulo.
  // A atualização diária remove lançamentos que já passaram; a mensal muda o cabeçalho e a régua.
  const currentDateInSaoPaulo = () => {
    const parts = new Intl.DateTimeFormat('en-CA', { timeZone: 'America/Sao_Paulo', year: 'numeric', month: '2-digit', day: '2-digit' }).formatToParts(new Date());
    const values = Object.fromEntries(parts.map(part => [part.type, part.value]));
    return `${values.year}-${values.month}-${values.day}`;
  };
  let knownDate = currentDateInSaoPaulo();
  const checkDateRollover = () => {
    const date = currentDateInSaoPaulo();
    if (date === knownDate) return;
    knownDate = date;
    if (window.location.pathname === '/agenda') window.location.replace('/agenda');
  };
  window.setInterval(checkDateRollover, 60000);
  document.addEventListener('visibilitychange', () => {
    if (document.visibilityState === 'visible') checkDateRollover();
  });
})();
