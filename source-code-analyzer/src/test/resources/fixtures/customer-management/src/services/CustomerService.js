import axios from 'axios';

const BASE = '/o/customers';

const client = axios.create({
	baseURL: '/o/headless',
	timeout: 5000,
	headers: { Accept: 'application/json' },
});

export async function getCustomers(page = 1, pageSize = 20) {
	try {
		const response = await client.get(`${BASE}`, {
			params: { page, pageSize },
		});

		return response.data.items;
	}
	catch (error) {
		console.error('Failed to load customers', error);

		throw error;
	}
}

export const createCustomer = async (payload) => {
	const response = await client.post(BASE, payload);

	return response.data;
};

export function deleteCustomer(id) {
	return client.delete(`${BASE}/${id}`);
}
