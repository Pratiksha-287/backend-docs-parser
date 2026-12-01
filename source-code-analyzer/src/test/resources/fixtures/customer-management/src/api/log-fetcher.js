const LOG_URL = '/o/logs';

export const fetchLogs = async (since) => {
	const response = await fetch(`${LOG_URL}?since=${since}`, {
		method: 'GET',
		headers: { Accept: 'text/plain' },
	});

	if (!response.ok) {
		throw new Error('Request failed: ' + response.status);
	}

	return response.text();
};

export function sendEvent(name, payload) {
	return fetch('/o/events', {
		method: 'POST',
		headers: { 'Content-Type': 'application/json' },
		body: JSON.stringify({ name, payload }),
	}).catch(() => null);
}
