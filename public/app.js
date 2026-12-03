const state = {
  activeTab: 'rider',
  token: localStorage.getItem('rideshare_token') || '',
  workspace: null,
  pendingOtpEmail: '',
  pendingOtpCode: '',
  placeTarget: 'dropoff',
  adminSection: 'applications',
  adminStatusFilter: 'pending',
  editingRejected: false,
  selectedRating: 5,
  attachedDocs: {
    identity_photo: 'sample://identity_scan.jpg',
    drivers_license_front: 'sample://license_front.jpg',
    vehicle_logbook: 'sample://vehicle_logbook.pdf',
    vehicle_insurance: 'sample://vehicle_insurance.pdf',
  },
};

function el(tag, attrs = {}, children = []) {
  const node = document.createElement(tag);
  for (const [k, v] of Object.entries(attrs)) {
    if (k === 'className') node.className = v;
    else if (k === 'textContent') node.textContent = v;
    else if (k === 'style') node.setAttribute('style', v);
    else if (k.startsWith('on') && typeof v === 'function') {
      node.addEventListener(k.slice(2).toLowerCase(), v);
    } else if (v !== undefined && v !== null && v !== false) {
      node.setAttribute(k, String(v));
    }
  }
  for (const child of Array.isArray(children) ? children : [children]) {
    if (child === null || child === undefined || child === false) continue;
    node.appendChild(typeof child === 'string' ? document.createTextNode(child) : child);
  }
  return node;
}

let toastTimer = null;
function showToast(message, isError = false) {
  const toast = document.getElementById('toast');
  toast.textContent = message;
  toast.className = isError ? 'toast error' : 'toast';
  toast.style.display = 'block';
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => {
    toast.style.display = 'none';
  }, 3500);
}

async function api(path, options = {}) {
  const headers = { 'Content-Type': 'application/json', ...(options.headers || {}) };
  if (state.token) {
    headers.Authorization = `Bearer ${state.token}`;
  }
  const res = await fetch(path, { ...options, headers });
  const data = await res.json().catch(() => ({}));
  if (!res.ok) {
    throw new Error(data.error || `Request failed (${res.status})`);
  }
  return data;
}

async function loadWorkspace(autoPickDefaultUser = false) {
  try {
    const ws = await api('/api/workspace');
    if (autoPickDefaultUser && !ws.currentUser && ws.users?.length) {
      const defaultRider = ws.users.find((u) => u.email === 'tadiwa.rider@rideshare.app');
      if (defaultRider) {
        const switched = await api('/api/auth/quick-switch', {
          method: 'POST',
          body: JSON.stringify({ user_id: defaultRider.id }),
        });
        state.token = switched.token;
        localStorage.setItem('rideshare_token', state.token);
        state.workspace = await api('/api/workspace');
        render();
        return;
      }
    }
    state.workspace = ws;
    render();
  } catch (err) {
    showToast(err.message, true);
  }
}

function formatMoney(amount) {
  return `$${Number(amount || 0).toFixed(2)}`;
}

function roleLabel(role) {
  if (role === 'driver') return 'Driver';
  if (role === 'admin') return 'Admin';
  return 'Rider';
}

function statusTag(status) {
  const map = {
    searching: ['Searching Bids', 'tag tag-amber'],
    accepted: ['Driver Assigned', 'tag tag-emerald'],
    in_transit: ['In Transit', 'tag tag-blue'],
    completed: ['Completed', 'tag tag-emerald'],
    cancelled: ['Cancelled', 'tag tag-red'],
    pending: ['Pending Review', 'tag tag-amber'],
    approved: ['Approved', 'tag tag-emerald'],
    rejected: ['Rejected', 'tag tag-red'],
  };
  const [label, cls] = map[status] || [status, 'tag'];
  return el('span', { className: cls, textContent: label });
}

function routeBox(pickup, dropoff) {
  return el('div', { className: 'route-box' }, [
    el('div', { className: 'route-stop' }, [
      el('div', { className: 'dot-pickup' }),
      el('div', {}, [
        el('div', { className: 'muted', textContent: 'Pickup' }),
        el('div', { style: 'font-size:13px;font-weight:600;', textContent: pickup }),
      ]),
    ]),
    el('div', { className: 'route-stop' }, [
      el('div', { className: 'dot-drop' }),
      el('div', {}, [
        el('div', { className: 'muted', textContent: 'Destination' }),
        el('div', { style: 'font-size:13px;font-weight:600;', textContent: dropoff }),
      ]),
    ]),
  ]);
}

function tabForRole(role) {
  if (role === 'driver') return 'driver';
  if (role === 'admin') return 'admin';
  return 'rider';
}

function renderTopBarAndTabs() {
  const ws = state.workspace;
  const user = ws?.currentUser;
  const accountBtn = document.getElementById('account-btn');
  accountBtn.textContent = user
    ? `${user.full_name.split(' ')[0]} · ${roleLabel(user.role)}`
    : 'Sign In';

  const unread = (ws?.emailInbox || []).filter((m) => !m.is_read).length;
  const badge = document.getElementById('inbox-count');
  if (unread > 0) {
    badge.style.display = 'inline-block';
    badge.textContent = String(unread);
  } else {
    badge.style.display = 'none';
  }

  document.querySelectorAll('.nav-tab').forEach((btn) => {
    btn.classList.toggle('active', btn.dataset.tab === state.activeTab);
  });
}

function renderAuthTab(root) {
  const ws = state.workspace;
  const currentUser = ws.currentUser;

  if (currentUser) {
    root.appendChild(
      el('div', { className: 'card' }, [
        el('div', { className: 'row-between' }, [
          el('div', {}, [
            el('div', { className: 'muted', textContent: 'Active Session' }),
            el('div', { className: 'card-title', textContent: currentUser.full_name }),
            el('div', {
              className: 'muted',
              textContent: `${currentUser.email} · ${currentUser.phone}`,
            }),
          ]),
          el('span', { className: 'tag tag-emerald', textContent: roleLabel(currentUser.role) }),
        ]),
        el(
          'button',
          {
            type: 'button',
            className: 'btn btn-outline btn-full',
            style: 'margin-top:12px;',
            onclick: () => {
              state.token = '';
              localStorage.removeItem('rideshare_token');
              loadWorkspace(false);
              showToast('Signed out.');
            },
          },
          'Sign Out',
        ),
      ]),
    );
  }

  const grid = el('div', { className: 'grid-2' });

  // Quick Switcher
  const switcherList = el('div', { className: 'stack' });
  for (const u of ws.users.filter((x) => x.is_email_verified === 1)) {
    const isActive = currentUser?.id === u.id;
    switcherList.appendChild(
      el(
        'button',
        {
          type: 'button',
          className: `user-chip ${isActive ? 'active' : ''}`,
          onclick: async () => {
            try {
              const res = await api('/api/auth/quick-switch', {
                method: 'POST',
                body: JSON.stringify({ user_id: u.id }),
              });
              state.token = res.token;
              localStorage.setItem('rideshare_token', state.token);
              state.activeTab = tabForRole(res.user.role);
              state.editingRejected = false;
              await loadWorkspace(false);
              showToast(`Switched to ${res.user.full_name} (${roleLabel(res.user.role)})`);
            } catch (err) {
              showToast(err.message, true);
            }
          },
        },
        [
          el('div', {}, [
            el('div', { style: 'font-size:13px;font-weight:700;', textContent: u.full_name }),
            el('div', { className: 'muted', textContent: u.email }),
          ]),
          el('span', {
            className: `tag ${isActive ? 'tag-emerald' : 'tag-blue'}`,
            textContent: isActive ? `${roleLabel(u.role)} (Active)` : roleLabel(u.role),
          }),
        ],
      ),
    );
  }
  grid.appendChild(
    el('div', { className: 'card' }, [
      el('div', { className: 'card-header' }, [
        el('div', {}, [
          el('div', { className: 'card-title', textContent: 'Quick Role Switcher' }),
          el('div', { className: 'muted', textContent: 'Test Rider, Driver, and Admin journeys instantly' }),
        ]),
      ]),
      switcherList,
    ]),
  );

  // Auth + OTP Column
  const authCol = el('div', { className: 'stack' });

  // Register Form
  const regName = el('input', { type: 'text', placeholder: 'e.g. Alex Rider' });
  const regEmail = el('input', { type: 'email', placeholder: 'alex@rideshare.app' });
  const regPhone = el('input', { type: 'tel', placeholder: '+263 77 111 2222' });
  const regPass = el('input', { type: 'password', placeholder: 'Minimum 6 characters' });
  const regRole = el('select', {}, [
    el('option', { value: 'rider', textContent: 'Register as Rider' }),
    el('option', { value: 'driver', textContent: 'Register as Driver' }),
  ]);

  authCol.appendChild(
    el('div', { className: 'card stack' }, [
      el('div', { className: 'card-title', textContent: 'Register & Send 6-Digit Email OTP' }),
      el('div', {}, [el('label', { className: 'field-label', textContent: 'Role' }), regRole]),
      el('div', {}, [el('label', { className: 'field-label', textContent: 'Full Name' }), regName]),
      el('div', {}, [el('label', { className: 'field-label', textContent: 'Email' }), regEmail]),
      el('div', {}, [el('label', { className: 'field-label', textContent: 'Phone' }), regPhone]),
      el('div', {}, [el('label', { className: 'field-label', textContent: 'Password' }), regPass]),
      el(
        'button',
        {
          type: 'button',
          className: 'btn btn-emerald btn-full',
          onclick: async () => {
            try {
              const res = await api('/api/auth/register', {
                method: 'POST',
                body: JSON.stringify({
                  full_name: regName.value,
                  email: regEmail.value,
                  phone: regPhone.value,
                  password: regPass.value,
                  role: regRole.value,
                }),
              });
              state.pendingOtpEmail = res.email;
              await loadWorkspace(false);
              showToast(res.message);
            } catch (err) {
              showToast(err.message, true);
            }
          },
        },
        'Send 6-Digit Email Code',
      ),
    ]),
  );

  // Verify OTP Form
  const otpEmailInput = el('input', {
    type: 'email',
    value: state.pendingOtpEmail,
    placeholder: 'Account email',
  });
  const otpCodeInput = el('input', {
    type: 'text',
    maxlength: '6',
    className: 'tnum',
    value: state.pendingOtpCode,
    placeholder: '6-digit code (e.g. 482915)',
    style: 'font-size:18px;font-weight:800;letter-spacing:4px;',
  });

  authCol.appendChild(
    el('div', { className: 'card stack' }, [
      el('div', { className: 'row-between' }, [
        el('div', { className: 'card-title', textContent: 'Email Verification Code' }),
        el(
          'button',
          {
            type: 'button',
            className: 'btn btn-outline',
            style: 'padding:5px 10px;font-size:11px;',
            onclick: openInboxModal,
          },
          'Open Inbox',
        ),
      ]),
      el('div', {}, [el('label', { className: 'field-label', textContent: 'Email' }), otpEmailInput]),
      el('div', {}, [
        el('label', { className: 'field-label', textContent: '6-Digit OTP' }),
        otpCodeInput,
      ]),
      el('div', { className: 'row' }, [
        el(
          'button',
          {
            type: 'button',
            className: 'btn btn-outline',
            style: 'flex:1;',
            onclick: async () => {
              try {
                const res = await api('/api/auth/resend-otp', {
                  method: 'POST',
                  body: JSON.stringify({ email: otpEmailInput.value }),
                });
                state.pendingOtpEmail = otpEmailInput.value.trim().toLowerCase();
                await loadWorkspace(false);
                showToast(res.message);
              } catch (err) {
                showToast(err.message, true);
              }
            },
          },
          'Resend Code',
        ),
        el(
          'button',
          {
            type: 'button',
            className: 'btn btn-navy',
            style: 'flex:1.3;',
            onclick: async () => {
              try {
                const res = await api('/api/auth/verify-email', {
                  method: 'POST',
                  body: JSON.stringify({
                    email: otpEmailInput.value,
                    code: otpCodeInput.value,
                  }),
                });
                state.token = res.token;
                localStorage.setItem('rideshare_token', state.token);
                state.pendingOtpCode = '';
                state.activeTab = tabForRole(res.user.role);
                await loadWorkspace(false);
                showToast(`Verified! Signed in as ${res.user.full_name}.`);
              } catch (err) {
                showToast(err.message, true);
              }
            },
          },
          'Verify Email',
        ),
      ]),
    ]),
  );

  // Login Form
  const loginEmail = el('input', { type: 'email', value: 'tadiwa.rider@rideshare.app' });
  const loginPass = el('input', { type: 'password', value: 'Rideshare2026!' });
  authCol.appendChild(
    el('div', { className: 'card stack' }, [
      el('div', { className: 'card-title', textContent: 'Sign In with Email & Password' }),
      el('div', {}, [el('label', { className: 'field-label', textContent: 'Email' }), loginEmail]),
      el('div', {}, [el('label', { className: 'field-label', textContent: 'Password' }), loginPass]),
      el(
        'button',
        {
          type: 'button',
          className: 'btn btn-emerald btn-full',
          onclick: async () => {
            try {
              const res = await api('/api/auth/login', {
                method: 'POST',
                body: JSON.stringify({ email: loginEmail.value, password: loginPass.value }),
              });
              state.token = res.token;
              localStorage.setItem('rideshare_token', state.token);
              state.activeTab = tabForRole(res.user.role);
              await loadWorkspace(false);
              showToast(`Welcome back, ${res.user.full_name}.`);
            } catch (err) {
              showToast(err.message, true);
            }
          },
        },
        'Log In',
      ),
    ]),
  );

  grid.appendChild(authCol);
  root.appendChild(grid);
}

function renderRiderTab(root) {
  const ws = state.workspace;
  const user = ws.currentUser;
  if (!user || user.role !== 'rider') {
    root.appendChild(
      el('div', { className: 'banner' }, [
        el('strong', { textContent: 'Rider Account Required' }),
        user
          ? `You are signed in as ${roleLabel(user.role)}. Switch to a Rider account in Auth & OTP.`
          : 'Sign in as a Rider to propose fares and track rides.',
      ]),
    );
    root.appendChild(
      el(
        'button',
        {
          type: 'button',
          className: 'btn btn-navy',
          onclick: () => {
            state.activeTab = 'auth';
            render();
          },
        },
        'Open Auth & Role Switcher',
      ),
    );
    return;
  }

  const pickupInput = el('input', { type: 'text', value: 'Samora Machel Ave, Harare' });
  const dropoffInput = el('input', { type: 'text', value: 'Avondale Shopping Centre' });
  const fareInput = el('input', {
    type: 'number',
    step: '0.50',
    value: '5.00',
    className: 'tnum',
    style: 'font-size:17px;font-weight:800;color:var(--emerald);',
  });

  // Saved Places Card
  const placesRow = el('div', { className: 'places-row' });
  for (const loc of ws.savedLocations) {
    placesRow.appendChild(
      el(
        'button',
        {
          type: 'button',
          className: 'place-btn',
          onclick: () => {
            if (state.placeTarget === 'dropoff') dropoffInput.value = loc.address;
            else pickupInput.value = loc.address;
            showToast(`Set ${state.placeTarget === 'dropoff' ? 'destination' : 'pickup'} to ${loc.label}`);
          },
        },
        [
          el('div', { style: 'font-size:12px;font-weight:700;', textContent: loc.label }),
          el('div', {
            className: 'muted',
            style: 'white-space:nowrap;overflow:hidden;text-overflow:ellipsis;max-width:140px;',
            textContent: loc.address,
          }),
        ],
      ),
    );
  }

  const placeLabelInput = el('input', { type: 'text', placeholder: 'Label (e.g. Gym)' });
  const placeAddressInput = el('input', { type: 'text', placeholder: 'Street address' });

  root.appendChild(
    el('div', { className: 'card stack' }, [
      el('div', { className: 'row-between' }, [
        el('div', {}, [
          el('div', { className: 'card-title', textContent: 'Saved Places' }),
          el('div', {
            className: 'muted',
            textContent:
              state.placeTarget === 'dropoff'
                ? 'Tap a saved place to fill Destination'
                : 'Tap a saved place to fill Pickup',
          }),
        ]),
        el(
          'button',
          {
            type: 'button',
            className: 'btn btn-outline',
            style: 'padding:6px 10px;font-size:12px;',
            onclick: () => {
              state.placeTarget = state.placeTarget === 'dropoff' ? 'pickup' : 'dropoff';
              render();
            },
          },
          state.placeTarget === 'dropoff' ? 'Target: Drop-off' : 'Target: Pickup',
        ),
      ]),
      ws.savedLocations.length
        ? placesRow
        : el('div', { className: 'muted', textContent: 'No saved locations yet.' }),
      el('div', { className: 'row' }, [
        el('div', { style: 'flex:1;' }, [placeLabelInput]),
        el('div', { style: 'flex:2;' }, [placeAddressInput]),
        el(
          'button',
          {
            type: 'button',
            className: 'btn btn-navy',
            onclick: async () => {
              try {
                await api('/api/saved-locations', {
                  method: 'POST',
                  body: JSON.stringify({
                    label: placeLabelInput.value,
                    address: placeAddressInput.value,
                  }),
                });
                await loadWorkspace(false);
                showToast('Saved location added.');
              } catch (err) {
                showToast(err.message, true);
              }
            },
          },
          'Save',
        ),
      ]),
    ]),
  );

  const activeRide = ws.riderRides.find(
    (r) =>
      ['searching', 'accepted', 'in_transit'].includes(r.status) ||
      (r.status === 'completed' && !r.rating),
  );

  if (activeRide) {
    const activeCard = el('div', { className: 'card stack' }, [
      el('div', { className: 'row-between' }, [
        statusTag(activeRide.status),
        el('div', {
          className: 'tnum',
          style: 'font-size:18px;font-weight:800;color:var(--emerald);',
          textContent: formatMoney(activeRide.final_agreed_fare ?? activeRide.proposed_fare),
        }),
      ]),
      routeBox(activeRide.pickup_address, activeRide.dropoff_address),
    ]);

    if (activeRide.status === 'searching') {
      activeCard.appendChild(
        el('div', { className: 'row-between' }, [
          el('div', {
            className: 'muted',
            textContent: `Awaiting driver bids (${activeRide.bids.length})`,
          }),
          el(
            'button',
            {
              type: 'button',
              className: 'btn btn-outline',
              style: 'color:var(--red);padding:6px 12px;',
              onclick: async () => {
                try {
                  await api(`/api/rides/${activeRide.id}/cancel`, { method: 'POST', body: '{}' });
                  await loadWorkspace(false);
                  showToast('Ride proposal cancelled.');
                } catch (err) {
                  showToast(err.message, true);
                }
              },
            },
            'Cancel Request',
          ),
        ]),
      );

      for (const bid of activeRide.bids.filter((b) => b.status === 'pending')) {
        const isCounter = Number(bid.bid_amount) !== Number(activeRide.proposed_fare);
        const d = bid.driver;
        activeCard.appendChild(
          el('div', { className: 'card stack', style: 'background:var(--slate-alt);' }, [
            el('div', { className: 'row-between' }, [
              el('div', {}, [
                el('div', {
                  style: 'font-size:14px;font-weight:700;',
                  textContent: `${d?.full_name || 'Driver'} · ${d?.average_rating ?? 5.0} ★ (${d?.completed_trips ?? 0} trips)`,
                }),
                el('div', {
                  className: 'muted',
                  textContent: d?.license_plate
                    ? `${d.color} ${d.make} ${d.model} · ${d.license_plate}`
                    : 'Verified vehicle',
                }),
                bid.notes
                  ? el('div', { style: 'font-size:12px;margin-top:4px;', textContent: `“${bid.notes}”` })
                  : null,
              ]),
              el('div', { style: 'text-align:right;' }, [
                el('div', {
                  className: 'tnum',
                  style: 'font-size:18px;font-weight:800;color:var(--emerald);',
                  textContent: formatMoney(bid.bid_amount),
                }),
                el('div', {
                  className: 'muted',
                  textContent: isCounter ? 'Counter-offer' : 'Exact offer',
                }),
              ]),
            ]),
            el(
              'button',
              {
                type: 'button',
                className: 'btn btn-emerald btn-full',
                onclick: async () => {
                  try {
                    const res = await api(`/api/rides/${activeRide.id}/accept-bid`, {
                      method: 'POST',
                      body: JSON.stringify({ bid_id: bid.id }),
                    });
                    await loadWorkspace(false);
                    showToast(`Driver assigned! Your boarding PIN is ${res.boarding_pin}.`);
                  } catch (err) {
                    showToast(err.message, true);
                  }
                },
              },
              'Accept Offer & Get PIN',
            ),
          ]),
        );
      }
    } else if (activeRide.status === 'accepted') {
      activeCard.appendChild(
        el('div', { className: 'pin-card' }, [
          el('div', { style: 'font-size:11px;color:#94a3b8;text-transform:uppercase;', textContent: 'Boarding PIN' }),
          el('div', {
            className: 'pin-digits tnum',
            textContent: String(activeRide.boarding_pin || '0000').split('').join(' '),
          }),
          el('div', {
            style: 'font-size:12px;color:#cbd5e1;',
            textContent: 'Share this 4-digit code with your driver upon entering the vehicle.',
          }),
        ]),
      );
      if (activeRide.driver) {
        activeCard.appendChild(
          el('div', { className: 'muted', textContent: `Driver: ${activeRide.driver.full_name} · ${activeRide.driver.color} ${activeRide.driver.make} ${activeRide.driver.model} (${activeRide.driver.license_plate})` }),
        );
      }
    } else if (activeRide.status === 'in_transit') {
      activeCard.appendChild(
        el('div', { className: 'card', style: 'background:var(--blue-soft);border-color:#bfdbfe;color:var(--blue);font-weight:600;font-size:13px;' },
          'Boarding PIN verified. Trip is currently in transit to your destination.'),
      );
    } else if (activeRide.status === 'completed' && !activeRide.rating) {
      const feedbackInput = el('textarea', { rows: '2', placeholder: 'Optional trip feedback...' });
      const starRow = el('div', { className: 'star-row' });
      for (let s = 1; s <= 5; s++) {
        starRow.appendChild(
          el(
            'button',
            {
              type: 'button',
              className: `star-btn ${s <= state.selectedRating ? 'active' : ''}`,
              onclick: () => {
                state.selectedRating = s;
                render();
              },
            },
            `★ ${s}`,
          ),
        );
      }
      activeCard.appendChild(
        el('div', { className: 'card stack', style: 'background:var(--emerald-soft);border-color:#a7f3d0;' }, [
          el('div', {
            style: 'font-weight:700;color:var(--emerald);',
            textContent: `Trip Completed · Rate ${activeRide.driver?.full_name || 'your driver'}`,
          }),
          starRow,
          feedbackInput,
          el(
            'button',
            {
              type: 'button',
              className: 'btn btn-emerald btn-full',
              onclick: async () => {
                try {
                  await api(`/api/rides/${activeRide.id}/rate`, {
                    method: 'POST',
                    body: JSON.stringify({
                      rating_score: state.selectedRating,
                      feedback_text: feedbackInput.value,
                    }),
                  });
                  await loadWorkspace(false);
                  showToast('Thank you for rating your trip!');
                } catch (err) {
                  showToast(err.message, true);
                }
              },
            },
            'Submit Rating',
          ),
        ]),
      );
    }

    root.appendChild(activeCard);
  } else {
    root.appendChild(
      el('div', { className: 'card stack' }, [
        el('div', { className: 'card-title', textContent: 'Propose Ride & Fare' }),
        el('div', {}, [el('label', { className: 'field-label', textContent: 'Pickup Location' }), pickupInput]),
        el('div', {}, [el('label', { className: 'field-label', textContent: 'Destination' }), dropoffInput]),
        el('div', {}, [el('label', { className: 'field-label', textContent: 'Offered Fare ($ USD)' }), fareInput]),
        el(
          'button',
          {
            type: 'button',
            className: 'btn btn-emerald btn-full',
            onclick: async () => {
              try {
                await api('/api/rides/propose', {
                  method: 'POST',
                  body: JSON.stringify({
                    pickup_address: pickupInput.value,
                    dropoff_address: dropoffInput.value,
                    proposed_fare: Number(fareInput.value),
                  }),
                });
                await loadWorkspace(false);
                showToast('Ride proposal live! Waiting for driver offers.');
              } catch (err) {
                showToast(err.message, true);
              }
            },
          },
          'Find Driver Offers',
        ),
      ]),
    );
  }

  const history = ws.riderRides.filter((r) => r.id !== activeRide?.id);
  if (history.length) {
    root.appendChild(el('div', { className: 'card-title', textContent: 'Recent Trips' }));
    for (const r of history) {
      root.appendChild(
        el('div', { className: 'card stack' }, [
          el('div', { className: 'row-between' }, [
            statusTag(r.status),
            el('div', {
              className: 'tnum',
              style: 'font-weight:800;color:var(--emerald);',
              textContent: formatMoney(r.final_agreed_fare ?? r.proposed_fare),
            }),
          ]),
          routeBox(r.pickup_address, r.dropoff_address),
          r.rating
            ? el('div', {
                className: 'muted',
                textContent: `Rated ${r.rating.rating_score}/5 ★ ${r.rating.feedback_text ? `· ${r.rating.feedback_text}` : ''}`,
              })
            : null,
        ]),
      );
    }
  }
}

function renderDriverTab(root) {
  const ws = state.workspace;
  const user = ws.currentUser;
  if (!user || user.role !== 'driver') {
    root.appendChild(
      el('div', { className: 'banner' }, [
        el('strong', { textContent: 'Driver Account Required' }),
        user
          ? `You are signed in as ${roleLabel(user.role)}. Switch to a Driver account in Auth & OTP.`
          : 'Sign in or register as a Driver to complete onboarding and accept rides.',
      ]),
    );
    root.appendChild(
      el(
        'button',
        {
          type: 'button',
          className: 'btn btn-navy',
          onclick: () => {
            state.activeTab = 'auth';
            render();
          },
        },
        'Open Auth & Role Switcher',
      ),
    );
    return;
  }

  const app = ws.driverApplication;
  if (!app || state.editingRejected) {
    const addr = el('input', { type: 'text', value: app?.physical_address || '' });
    const ecName = el('input', { type: 'text', value: app?.emergency_contact_name || '' });
    const ecPhone = el('input', { type: 'tel', value: app?.emergency_contact_phone || '' });
    const idType = el('select', {}, [
      el('option', { value: 'national_id', textContent: 'National ID' }),
      el('option', { value: 'passport', textContent: 'Passport' }),
    ]);
    if (app?.id_type) idType.value = app.id_type;
    const idNum = el('input', { type: 'text', value: app?.id_number || '' });
    const licNum = el('input', { type: 'text', value: app?.license_number || '' });
    const make = el('input', { type: 'text', value: app?.make || '' });
    const model = el('input', { type: 'text', value: app?.model || '' });
    const year = el('input', { type: 'number', value: String(app?.production_year || 2020) });
    const color = el('input', { type: 'text', value: app?.color || '' });
    const seats = el('input', { type: 'number', value: String(app?.seating_capacity || 4) });
    const plate = el('input', { type: 'text', value: app?.license_plate || '' });

    root.appendChild(
      el('div', { className: 'card stack' }, [
        el('div', { className: 'card-title', textContent: 'Driver & Vehicle Onboarding' }),
        el('div', { className: 'grid-2' }, [
          el('div', {}, [el('label', { className: 'field-label', textContent: 'Physical Address' }), addr]),
          el('div', {}, [el('label', { className: 'field-label', textContent: 'ID Type' }), idType]),
          el('div', {}, [el('label', { className: 'field-label', textContent: 'ID Number' }), idNum]),
          el('div', {}, [el('label', { className: 'field-label', textContent: "Driver's License No." }), licNum]),
          el('div', {}, [el('label', { className: 'field-label', textContent: 'Emergency Contact Name' }), ecName]),
          el('div', {}, [el('label', { className: 'field-label', textContent: 'Emergency Contact Phone' }), ecPhone]),
          el('div', {}, [el('label', { className: 'field-label', textContent: 'Vehicle Make' }), make]),
          el('div', {}, [el('label', { className: 'field-label', textContent: 'Vehicle Model' }), model]),
          el('div', {}, [el('label', { className: 'field-label', textContent: 'Production Year' }), year]),
          el('div', {}, [el('label', { className: 'field-label', textContent: 'Color' }), color]),
          el('div', {}, [el('label', { className: 'field-label', textContent: 'Seats' }), seats]),
          el('div', {}, [el('label', { className: 'field-label', textContent: 'License Plate' }), plate]),
        ]),
        el(
          'div',
          { className: 'muted', textContent: `Verification docs ready: ${Object.keys(state.attachedDocs).length} files attached.` },
        ),
        el(
          'button',
          {
            type: 'button',
            className: 'btn btn-emerald btn-full',
            onclick: async () => {
              try {
                const res = await api('/api/driver/onboard', {
                  method: 'POST',
                  body: JSON.stringify({
                    physical_address: addr.value,
                    emergency_contact_name: ecName.value,
                    emergency_contact_phone: ecPhone.value,
                    id_type: idType.value,
                    id_number: idNum.value,
                    license_number: licNum.value,
                    make: make.value,
                    model: model.value,
                    production_year: Number(year.value),
                    color: color.value,
                    seating_capacity: Number(seats.value),
                    license_plate: plate.value,
                    documents: Object.entries(state.attachedDocs).map(([document_type, file_url]) => ({
                      document_type,
                      file_url,
                    })),
                  }),
                });
                state.editingRejected = false;
                await loadWorkspace(false);
                showToast(res.message);
              } catch (err) {
                showToast(err.message, true);
              }
            },
          },
          'Submit Driver Application',
        ),
      ]),
    );
    return;
  }

  if (app.application_status === 'pending') {
    root.appendChild(
      el('div', { className: 'banner' }, [
        el('strong', { textContent: 'Application Pending Review' }),
        'Your identity and vehicle verification documents are awaiting Admin review.',
      ]),
    );
  } else if (app.application_status === 'rejected') {
    root.appendChild(
      el('div', { className: 'card stack', style: 'background:var(--red-soft);border-color:#fecaca;color:var(--red);' }, [
        el('div', { style: 'font-weight:700;', textContent: 'Application Rejected' }),
        el('div', { textContent: app.review_notes || 'Please update your details and resubmit.' }),
        el(
          'button',
          {
            type: 'button',
            className: 'btn btn-navy',
            onclick: () => {
              state.editingRejected = true;
              render();
            },
          },
          'Edit & Resubmit Application',
        ),
      ]),
    );
  } else {
    root.appendChild(
      el('div', { className: 'card row-between' }, [
        el('div', {}, [
          el('div', { className: 'card-title', textContent: app.full_name }),
          el('div', {
            className: 'muted',
            textContent: `${app.color} ${app.make} ${app.model} (${app.production_year}) · ${app.license_plate} · Rating ${app.average_rating} ★ (${app.completed_trips} trips)`,
          }),
        ]),
        statusTag('approved'),
      ]),
    );

    const activeTrips = ws.driverAssignedRides.filter((r) => ['accepted', 'in_transit'].includes(r.status));
    if (activeTrips.length) {
      root.appendChild(el('div', { className: 'card-title', textContent: 'Active Assigned Trip' }));
      for (const trip of activeTrips) {
        const card = el('div', { className: 'card stack' }, [
          el('div', { className: 'row-between' }, [
            statusTag(trip.status),
            el('div', {
              className: 'tnum',
              style: 'font-size:18px;font-weight:800;color:var(--emerald);',
              textContent: formatMoney(trip.final_agreed_fare ?? trip.proposed_fare),
            }),
          ]),
          el('div', { className: 'muted', textContent: `Rider: ${trip.rider?.full_name} · ${trip.rider?.phone}` }),
          routeBox(trip.pickup_address, trip.dropoff_address),
        ]);

        if (trip.status === 'accepted') {
          const pinInput = el('input', {
            type: 'text',
            maxlength: '4',
            className: 'tnum',
            placeholder: 'Enter 4-digit boarding PIN',
            style: 'font-size:18px;font-weight:800;letter-spacing:5px;',
          });
          card.appendChild(
            el('div', { className: 'pin-card stack' }, [
              el('div', { style: 'font-weight:700;font-size:13px;', textContent: "Verify Rider's 4-Digit Boarding PIN" }),
              pinInput,
              el(
                'button',
                {
                  type: 'button',
                  className: 'btn btn-emerald btn-full',
                  onclick: async () => {
                    try {
                      const res = await api(`/api/rides/${trip.id}/verify-boarding-pin`, {
                        method: 'POST',
                        body: JSON.stringify({ pin: pinInput.value }),
                      });
                      await loadWorkspace(false);
                      showToast(res.message);
                    } catch (err) {
                      showToast(err.message, true);
                    }
                  },
                },
                'Verify PIN & Start Trip',
              ),
            ]),
          );
        } else if (trip.status === 'in_transit') {
          card.appendChild(
            el(
              'button',
              {
                type: 'button',
                className: 'btn btn-emerald btn-full',
                onclick: async () => {
                  try {
                    const res = await api(`/api/rides/${trip.id}/complete`, { method: 'POST', body: '{}' });
                    await loadWorkspace(false);
                    showToast(res.message);
                  } catch (err) {
                    showToast(err.message, true);
                  }
                },
              },
              'Complete Trip & Collect Fare',
            ),
          );
        }

        root.appendChild(card);
      }
    }

    root.appendChild(
      el('div', {
        className: 'card-title',
        textContent: `Nearby Ride Requests (${ws.searchingRides.length})`,
      }),
    );

    if (!ws.searchingRides.length) {
      root.appendChild(
        el('div', { className: 'card muted', textContent: 'No open ride proposals right now.' }),
      );
    } else {
      for (const ride of ws.searchingRides) {
        const myBid = ride.bids.find((b) => b.driver_profile_id === app.id && b.status === 'pending');
        const counterAmount = el('input', {
          type: 'number',
          step: '0.50',
          value: String((Number(ride.proposed_fare) + 1).toFixed(2)),
          className: 'tnum',
        });
        const counterNotes = el('input', {
          type: 'text',
          placeholder: 'Optional note (e.g. 3 mins away)',
        });

        const card = el('div', { className: 'card stack' }, [
          el('div', { className: 'row-between' }, [
            el('div', { style: 'font-weight:700;', textContent: ride.rider?.full_name || 'Rider' }),
            el('div', {
              className: 'tnum',
              style: 'font-size:19px;font-weight:800;color:var(--emerald);',
              textContent: formatMoney(ride.proposed_fare),
            }),
          ]),
          routeBox(ride.pickup_address, ride.dropoff_address),
        ]);

        if (myBid) {
          card.appendChild(
            el('div', {
              className: 'tag tag-emerald',
              textContent: `Offer Sent: ${formatMoney(myBid.bid_amount)} (Awaiting rider)`,
            }),
          );
        } else {
          card.appendChild(
            el('div', { className: 'row' }, [
              el('div', { style: 'flex:1;' }, [counterAmount]),
              el('div', { style: 'flex:1.5;' }, [counterNotes]),
            ]),
          );
          card.appendChild(
            el('div', { className: 'row' }, [
              el(
                'button',
                {
                  type: 'button',
                  className: 'btn btn-outline',
                  style: 'flex:1;',
                  onclick: async () => {
                    try {
                      await api(`/api/rides/${ride.id}/bids`, {
                        method: 'POST',
                        body: JSON.stringify({
                          bid_amount: Number(counterAmount.value),
                          notes: counterNotes.value,
                        }),
                      });
                      await loadWorkspace(false);
                      showToast('Counter-offer sent to rider!');
                    } catch (err) {
                      showToast(err.message, true);
                    }
                  },
                },
                'Send Counter-Offer',
              ),
              el(
                'button',
                {
                  type: 'button',
                  className: 'btn btn-emerald',
                  style: 'flex:1;',
                  onclick: async () => {
                    try {
                      await api(`/api/rides/${ride.id}/bids`, {
                        method: 'POST',
                        body: JSON.stringify({
                          bid_amount: Number(ride.proposed_fare),
                          notes: 'Accepting your fare, ready to pick up.',
                        }),
                      });
                      await loadWorkspace(false);
                      showToast('Exact fare offer sent to rider!');
                    } catch (err) {
                      showToast(err.message, true);
                    }
                  },
                },
                `Accept ${formatMoney(ride.proposed_fare)}`,
              ),
            ]),
          );
        }

        root.appendChild(card);
      }
    }
  }
}

function renderAdminTab(root) {
  const ws = state.workspace;
  const user = ws.currentUser;
  if (!user || user.role !== 'admin') {
    root.appendChild(
      el('div', { className: 'banner' }, [
        el('strong', { textContent: 'Admin Portal Restricted' }),
        user
          ? `You are signed in as ${roleLabel(user.role)}. Switch to Platform Admin in Auth & OTP.`
          : 'Sign in as Platform Admin to inspect driver documents and approve applications.',
      ]),
    );
    root.appendChild(
      el(
        'button',
        {
          type: 'button',
          className: 'btn btn-navy',
          onclick: () => {
            state.activeTab = 'auth';
            render();
          },
        },
        'Open Auth & Role Switcher',
      ),
    );
    return;
  }

  const apps = ws.allApplications || [];
  const rides = ws.allPlatformRides || [];
  const pendingCount = apps.filter((a) => a.application_status === 'pending').length;
  const approvedCount = apps.filter((a) => a.application_status === 'approved').length;
  const activeCount = rides.filter((r) => ['searching', 'accepted', 'in_transit'].includes(r.status)).length;
  const volume = rides
    .filter((r) => r.status === 'completed')
    .reduce((acc, r) => acc + Number(r.final_agreed_fare ?? r.proposed_fare ?? 0), 0);

  root.appendChild(
    el('div', { className: 'kpi-grid' }, [
      el('div', { className: 'card' }, [
        el('div', { className: 'muted', textContent: 'Pending Drivers' }),
        el('div', { className: 'kpi-value tnum', style: 'color:var(--amber);', textContent: String(pendingCount) }),
      ]),
      el('div', { className: 'card' }, [
        el('div', { className: 'muted', textContent: 'Approved Drivers' }),
        el('div', { className: 'kpi-value tnum', textContent: String(approvedCount) }),
      ]),
      el('div', { className: 'card' }, [
        el('div', { className: 'muted', textContent: 'Active Trips' }),
        el('div', { className: 'kpi-value tnum', style: 'color:var(--navy);', textContent: String(activeCount) }),
      ]),
      el('div', { className: 'card' }, [
        el('div', { className: 'muted', textContent: 'Completed Volume' }),
        el('div', { className: 'kpi-value tnum', textContent: formatMoney(volume) }),
      ]),
    ]),
  );

  root.appendChild(
    el('div', { className: 'row' }, [
      el(
        'button',
        {
          type: 'button',
          className: `btn ${state.adminSection === 'applications' ? 'btn-navy' : 'btn-outline'}`,
          style: 'flex:1;',
          onclick: () => {
            state.adminSection = 'applications';
            render();
          },
        },
        `Driver Applications (${pendingCount} Pending)`,
      ),
      el(
        'button',
        {
          type: 'button',
          className: `btn ${state.adminSection === 'trips' ? 'btn-navy' : 'btn-outline'}`,
          style: 'flex:1;',
          onclick: () => {
            state.adminSection = 'trips';
            render();
          },
        },
        `Trip Monitor (${rides.length})`,
      ),
    ]),
  );

  if (state.adminSection === 'applications') {
    root.appendChild(
      el('div', { className: 'row' }, [
        ...['pending', 'approved', 'rejected'].map((st) =>
          el(
            'button',
            {
              type: 'button',
              className: `btn ${state.adminStatusFilter === st ? 'btn-emerald' : 'btn-outline'}`,
              style: 'flex:1;text-transform:capitalize;',
              onclick: () => {
                state.adminStatusFilter = st;
                render();
              },
            },
            `${st} (${apps.filter((a) => a.application_status === st).length})`,
          ),
        ),
      ]),
    );

    const filtered = apps.filter((a) => a.application_status === state.adminStatusFilter);
    if (!filtered.length) {
      root.appendChild(el('div', { className: 'card muted', textContent: `No ${state.adminStatusFilter} applications.` }));
    } else {
      for (const app of filtered) {
        const notesInput = el('input', {
          type: 'text',
          value: app.review_notes || '',
          placeholder: 'Optional review notes...',
        });
        const card = el('div', { className: 'card stack' }, [
          el('div', { className: 'row-between' }, [
            el('div', {}, [
              el('div', { className: 'card-title', textContent: app.full_name }),
              el('div', { className: 'muted', textContent: `${app.email} · ${app.phone}` }),
            ]),
            statusTag(app.application_status),
          ]),
          el('div', {
            style: 'font-size:13px;',
            textContent: `Vehicle: ${app.color} ${app.make} ${app.model} (${app.production_year}) · Plate ${app.license_plate} · ID ${app.id_number} · License ${app.license_number}`,
          }),
          el('div', {
            className: 'muted',
            textContent: `Documents (${app.documents.length}): ${app.documents.map((d) => d.document_type).join(', ')}`,
          }),
        ]);

        if (app.application_status === 'pending') {
          card.appendChild(notesInput);
          card.appendChild(
            el('div', { className: 'row' }, [
              el(
                'button',
                {
                  type: 'button',
                  className: 'btn btn-emerald',
                  style: 'flex:1;',
                  onclick: async () => {
                    try {
                      const res = await api(`/api/admin/applications/${app.id}/review`, {
                        method: 'PATCH',
                        body: JSON.stringify({
                          action: 'approve',
                          review_notes: notesInput.value || 'Verified by Admin.',
                        }),
                      });
                      await loadWorkspace(false);
                      showToast(res.message);
                    } catch (err) {
                      showToast(err.message, true);
                    }
                  },
                },
                'Approve Driver',
              ),
              el(
                'button',
                {
                  type: 'button',
                  className: 'btn btn-danger',
                  style: 'flex:1;',
                  onclick: async () => {
                    try {
                      const res = await api(`/api/admin/applications/${app.id}/review`, {
                        method: 'PATCH',
                        body: JSON.stringify({
                          action: 'reject',
                          review_notes: notesInput.value || 'Documents require updates.',
                        }),
                      });
                      await loadWorkspace(false);
                      showToast(res.message);
                    } catch (err) {
                      showToast(err.message, true);
                    }
                  },
                },
                'Reject',
              ),
            ]),
          );
        }
        root.appendChild(card);
      }
    }
  } else {
    for (const r of rides) {
      root.appendChild(
        el('div', { className: 'card stack' }, [
          el('div', { className: 'row-between' }, [
            statusTag(r.status),
            el('div', {
              className: 'tnum',
              style: 'font-weight:800;color:var(--emerald);',
              textContent: formatMoney(r.final_agreed_fare ?? r.proposed_fare),
            }),
          ]),
          routeBox(r.pickup_address, r.dropoff_address),
          el('div', {
            className: 'muted',
            textContent: `Rider: ${r.rider?.full_name || 'N/A'} · Driver: ${r.driver?.full_name || `Awaiting bids (${r.bids.length})`}${r.boarding_pin ? ` · PIN ${r.boarding_pin}` : ''}`,
          }),
        ]),
      );
    }
  }
}

function renderInboxModal() {
  const list = document.getElementById('inbox-list');
  list.replaceChildren();
  const emails = state.workspace?.emailInbox || [];
  if (!emails.length) {
    list.appendChild(
      el('div', {
        className: 'card muted',
        textContent: 'No verification emails yet. Register an account in Auth & OTP to receive a 6-digit code.',
      }),
    );
    return;
  }

  for (const mail of emails) {
    list.appendChild(
      el('div', { className: 'card stack', style: 'background:var(--slate-alt);' }, [
        el('div', { className: 'row-between' }, [
          el('strong', { style: 'font-size:13px;', textContent: mail.recipient }),
          el('span', { className: 'muted', textContent: mail.subject }),
        ]),
        el('div', { className: 'muted', textContent: mail.body_preview }),
        el('div', { className: 'row-between' }, [
          el('span', {
            className: 'tnum',
            style: 'font-size:20px;font-weight:900;color:var(--emerald);letter-spacing:3px;',
            textContent: mail.code,
          }),
          el(
            'button',
            {
              type: 'button',
              className: 'btn btn-emerald',
              onclick: () => {
                state.pendingOtpEmail = mail.recipient;
                state.pendingOtpCode = mail.code;
                state.activeTab = 'auth';
                document.getElementById('inbox-modal').classList.remove('open');
                render();
                showToast(`Applied code for ${mail.recipient}`);
              },
            },
            'Apply Code',
          ),
        ]),
      ]),
    );
  }
}

async function openInboxModal() {
  document.getElementById('inbox-modal').classList.add('open');
  renderInboxModal();
  await api('/api/auth/inbox/read', { method: 'POST', body: '{}' }).catch(() => {});
  await loadWorkspace(false);
  renderInboxModal();
}

function render() {
  if (!state.workspace) return;
  renderTopBarAndTabs();
  const main = document.getElementById('main-content');
  main.replaceChildren();

  if (state.activeTab === 'auth') renderAuthTab(main);
  else if (state.activeTab === 'rider') renderRiderTab(main);
  else if (state.activeTab === 'driver') renderDriverTab(main);
  else if (state.activeTab === 'admin') renderAdminTab(main);
}

async function openExportModal() {
  document.getElementById('export-modal').classList.add('open');
  const list = document.getElementById('export-list');
  list.replaceChildren(el('div', { className: 'muted', textContent: 'Preparing module manifest...' }));
  try {
    const data = await api('/api/export/modules');
    list.replaceChildren();
    for (const mod of data.modules || []) {
      const btn = el(
        'a',
        {
          href: `/api/export/download?module=${encodeURIComponent(mod.id)}`,
          download: mod.filename,
          className: `btn ${mod.id === 'all' ? 'btn-emerald' : 'btn-navy'}`,
          style: 'text-decoration:none;white-space:nowrap;',
        },
        mod.id === 'all' ? `Download Full Archive (${mod.filename})` : `Download ${mod.format_badge}`,
      );
      list.appendChild(
        el('div', { className: 'card stack', style: 'background:var(--slate-alt);' }, [
          el('div', { className: 'row-between' }, [
            el('div', {}, [
              el('div', { style: 'font-size:14px;font-weight:700;', textContent: mod.title }),
              el('div', { className: 'muted', textContent: mod.description }),
            ]),
            el('span', { className: 'tag tag-emerald', textContent: mod.format_badge }),
          ]),
          el('div', {
            className: 'muted',
            textContent: `${mod.file_count} file(s) · ${mod.sample_files.join(', ')}`,
          }),
          btn,
        ]),
      );
    }
  } catch (err) {
    list.replaceChildren(el('div', { className: 'muted', textContent: err.message }));
  }
}

document.querySelectorAll('.nav-tab').forEach((btn) => {
  btn.addEventListener('click', () => {
    state.activeTab = btn.dataset.tab;
    render();
  });
});

document.getElementById('account-btn').addEventListener('click', () => {
  state.activeTab = 'auth';
  render();
});

document.getElementById('open-inbox-btn').addEventListener('click', openInboxModal);
document.getElementById('close-inbox-btn').addEventListener('click', () => {
  document.getElementById('inbox-modal').classList.remove('open');
});

document.getElementById('open-export-btn').addEventListener('click', openExportModal);
document.getElementById('close-export-btn').addEventListener('click', () => {
  document.getElementById('export-modal').classList.remove('open');
});

loadWorkspace(true);
