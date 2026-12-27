import { COMPANY } from '@/config/company';

export const companyEmail = () => COMPANY.emailParts.join('@');
export const companyPhone = () => COMPANY.phoneParts.join(' ');
